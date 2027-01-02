package br.com.edson.wifilimit.router;

import androidx.activity.ComponentActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import br.com.edson.wifilimit.R;
import br.com.edson.wifilimit.BuildConfig;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class RouterActivity extends ComponentActivity {
    private static final RouterSessionLease COOKIE_LEASE = new RouterSessionLease();
    private int INK=0xffe6ecf4, TEAL=0xff83bcd9, MUTED=0xffa5b2c2, BG=0xff030406, PANEL=0xff101720;
    private boolean dark=true, manualPanel, mirrorTest;
    private Button manageRules;
    private volatile Network pinnedNetwork;
    private volatile String pinnedGateway;
    private volatile boolean clearingCookies;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status;
    private RouterCardsView cards;
    private ScrollView scroll;
    private FrameLayout stage;
    private WebView web;
    private String reader, creator, previous;
    private int step, epoch, samples;
    private long deadline, progressAt;
    private int readRetries, scanRetries;
    private boolean documentRetried, verifyAfterNavigation;
    private boolean returningWithSession;
    private static final long RETURN_TIMEOUT = 12_000L;
    private static final long ROUTE_TIMEOUT = 1200L;
    private boolean waitingForWifi;
    private boolean ready, retryDocument, exiting;
    private volatile boolean active;
    private JSONObject reviewRule;
    private boolean sent, creationSubmitted, editingSchedule;
    private final Session session = new Session();
    private boolean loginPainted, nativeLogin, unsupportedLogin;
    private boolean tpLinkReadOnly;
    private RouterAdapters.Profile observedAdapter;

    // Only an independently verified inventory provider can authorize a command.
    // The physical TL-WR840N reader currently proves visible rows only.
    static TpLinkTransaction bindTpLink(RouterCardsView view, TpLinkWebViewCommands bridge,
            TpLinkTransaction.Inventory inventory, java.util.function.Consumer<String> outcome) {
        TpLinkTransaction tx=new TpLinkTransaction(bridge,inventory);
        view.setToggleListener((row,desired)->{
            JSONObject intent=row.optJSONObject("tpIntent");
            if(intent==null || row.optString("ref").isEmpty() || !"internet".equals(row.optString("tipo")) || row.optBoolean("duplicada") ||
               !(desired?"desligado":"ligado").equals(row.optString("estado"))) return false;
            try {
                JSONObject request=new JSONObject(intent.toString())
                    .put("kind",desired?"enable-owned":"disable-owned").put("explicitIntent",true);
                return tx.start(request,outcome,()->view.setInteractivity(true,row.optString("ref"),desired));
            } catch(JSONException invalid){return false;}
        });
        return tx;
    }
    private RouterUnavailableView unavailableView;
    private RouterLoginView loginView;
    private long loginAttemptAt;
    private LoginVault vault;
    private JSONObject pendingLogin;
    private String pendingNetwork;
    private long pendingLoginAt;
    private boolean autoTried;
    private Network awaitingSavePermission;
    private boolean permissionResolved, savePermissionGranted;
    private static final int WIFI_ID_PERMISSION = 41;
    private JSONArray lastConfirmedRows;
    private boolean pendingVisual;
    private LinearLayout tools;
    private TextView screenTitle, routerSubtitle, routerIp, versionLabel, loginCredit, loginLoading;
    private String versionName;
    private Button refreshButton, logout;
    private ConnectivityManager network;
    private final ConnectivityManager.NetworkCallback watch = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { runOnUiThread(() -> networkChanged()); }
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) {
            runOnUiThread(() -> networkChanged());
        }
        @Override public void onLinkPropertiesChanged(Network n, LinkProperties props) { runOnUiThread(() -> networkChanged()); }
        @Override public void onLost(Network n) { runOnUiThread(() -> networkChanged()); }
    };

    private void networkChanged() {
        if (!ready || !active || exiting) return;
        Network candidate = supportedNetwork();
        if (candidate == null || !candidate.equals(pinnedNetwork) || !java.util.Objects.equals(pinnedGateway,gatewayFor(candidate))) {
            if (pinnedNetwork != null || web != null) invalidateNetwork();
            if (candidate != null && !clearingCookies) refresh();
            else if (!waitingForWifi) waitForWifi();
        } else if (waitingForWifi && !clearingCookies) refresh();
    }

    private void waitForWifi() {
        waitingForWifi = true;
        restorePendingVisual();
        clearPendingLogin();
        reviewRule = null;
        cancelRead();
        session.begin();
        status.setText(session.authenticated ? "Conferindo conexão…" : "Conectando…");
        renderScreen();
        // Ao desbloquear a tela o Android pode demorar para informar a rede padrão.
        int token = epoch;
        handler.postDelayed(() -> {
            if (epoch != token || !active || !waitingForWifi) return;
            if (supportedNetwork()!=null) refresh();
            else {
                session.offline();
                status.setText(session.authenticated
                        ? "Sem Wi-Fi • mostrando o último estado" : "Conecte-se ao Wi-Fi de casa");
                renderScreen();
            }
        },1500);
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView label(String value, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    private GradientDrawable rounded(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(16));
        return shape;
    }
    private void protectScreenForRelease() {
        if (BuildConfig.QA_ALL_SCREEN_CAPTURE) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    @Override public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        // Dedicated non-exported router process has its own WebView cookie jar on API 28+.
        if (Build.VERSION.SDK_INT >= 28) {
            try { WebView.setDataDirectorySuffix("wifilimit_router"); }
            catch (IllegalStateException ignored) { /* Already initialized in this process. */ }
        }
        dark = getIntent().getBooleanExtra("dark",true);
        mirrorTest=BuildConfig.FAMILY_STAGING && getIntent().getBooleanExtra("mirror_test",false);
        if (!dark) { INK=0xff182b43; TEAL=0xff286cb6; MUTED=0xff596a7e; BG=0xfff8f9fc; PANEL=0xffedf1f5; }
        protectScreenForRelease();
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().setStatusBarColor(BG);
            getWindow().setNavigationBarColor(BG);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        // Always retain content margins, including when Android consumes insets.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        root.setPadding(dp(16), dp(8), dp(16), dp(8));
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(dp(16)+bars.left, dp(8)+bars.top, dp(16)+bars.right, dp(8)+bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        LinearLayout header = row();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.v1_logo);
        header.addView(icon,dp(42),dp(42));
        screenTitle = label("WiFi Limit",23,INK,true);
        screenTitle.setPadding(dp(8),0,0,0);
        header.addView(screenTitle,weight());
        logout = headerAction("Sair",R.drawable.ic_pure_logout);
        logout.setOnClickListener(v -> signOut());
        LinearLayout.LayoutParams logoutParams = new LinearLayout.LayoutParams(-2,-2);
        logoutParams.rightMargin=dp(2);
        header.addView(logout,logoutParams);
        root.addView(header);
        routerSubtitle = label("Meu Wi-Fi · ZTE F670L",15,TEAL,false);
        routerSubtitle.setPadding(0,dp(5),0,dp(5));
        routerSubtitle.setVisibility(View.GONE);
        root.addView(routerSubtitle);
        routerIp = label("",12,MUTED,false);
        routerIp.setVisibility(View.GONE);
        root.addView(routerIp);
        tools = row();
        status = label("Preparando…",14,MUTED,false);
        status.setPadding(0,dp(8),dp(6),dp(8));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        tools.addView(status,weight());
        refreshButton = action("Atualizar",true);
        refreshButton.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x331687ff),
                neonShape(dark?0xff142c43:0xffdce9f9,dark?0xff304052:0xffd7dfea,15),null));

        attachIcon(refreshButton,R.drawable.v1_icon_refresh,TEAL,18);
        refreshButton.setTypeface(Typeface.DEFAULT,Typeface.NORMAL);
        refreshButton.setOnClickListener(v -> {
            if (canScanZte()) startRead(true);
            else refresh();
        });
        tools.addView(refreshButton);
        tools.setPadding(0,dp(5),0,dp(14));
        root.addView(tools);
        manageRules=action("Painel original do roteador",false);
        manageRules.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x221687ff),
                neonShape(PANEL,dark?0xff304052:0xffd7dfea,15),null));
        // The vendor WebView is transport only; no manual panel action.
        manageRules.setVisibility(View.GONE);
        LinearLayout.LayoutParams manageLayout = new LinearLayout.LayoutParams(-1,-2);
        manageLayout.bottomMargin = dp(10);
        versionName = installedVersion();
        versionLabel = label("v"+versionName,12,MUTED,false);
        versionLabel.setGravity(Gravity.CENTER);
        versionLabel.setPadding(0,dp(6),0,dp(8));
        vault = new LoginVault(this);
        stage = new FrameLayout(this);
        stage.setBackgroundColor(BG);
        root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        cards = new RouterCardsView(this,dark);
        cards.setCreateListener(this::createDisabled);
        // Closed QA only until physical edit and readback are demonstrated.
        if (BuildConfig.QA_ALL_SCREEN_CAPTURE) cards.setEditListener(this::editDisabledSchedule);
        cards.setScanListener(() -> {
            if (active && !exiting && !manualPanel && reviewRule == null && web != null &&
                    session.screen == Session.Screen.CARDS && wifi()) startRead(true);
        });
        cards.setAclListener(() -> {
            if (tpLinkReadOnly && observedAdapter!=null && observedAdapter.supports(RouterAdapters.Feature.ACL_INSPECTION) &&
                    active && !exiting && !manualPanel && reviewRule == null &&
                    web != null && session.screen == Session.Screen.CARDS && wifi()) startRead(true,true);
        });
        cards.setToggleListener((rule,desired) -> onRuleToggle(rule,desired));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(cards);
        stage.addView(scroll);
        loginLoading=label("Preparando acesso ao roteador…",14,MUTED,false);
        loginLoading.setGravity(Gravity.CENTER);
        loginLoading.setBackgroundColor(BG);
        loginLoading.setVisibility(View.GONE);
        stage.addView(loginLoading,new FrameLayout.LayoutParams(-1,-1));
        loginView=new RouterLoginView(this,dark);
        loginView.setVisibility(View.GONE);
        loginView.setCaptureLock(()->protectScreenForRelease());
        loginView.enter.setOnClickListener(v -> askToSaveLogin());
        loginView.forget.setOnClickListener(v -> confirmForgetLogin());
        stage.addView(loginView,new FrameLayout.LayoutParams(-1,-1));
        Runnable openFamily=()-> {
            setResult(android.app.Activity.RESULT_FIRST_USER);
            finish();
        };
        cards.setFamilyFallback(openFamily);
        unavailableView = new RouterUnavailableView(this,dark,openFamily);
        unavailableView.setVisibility(View.GONE);
        stage.addView(unavailableView,new FrameLayout.LayoutParams(-1,-1));
        loginCredit = label("© Desenvolvido por Edson Meira",12,MUTED,false);
        loginCredit.setGravity(Gravity.CENTER);
        loginCredit.setPadding(0,dp(4),0,0);
        loginCredit.setVisibility(View.GONE);
        root.addView(manageRules,manageLayout);
        root.addView(loginCredit);
        root.addView(versionLabel);
        setContentView(root);
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                finish();
            }
        });
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(!dark);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightNavigationBars(!dark);
        ViewCompat.requestApplyInsets(root);
        try {
            RouterAdapters.Assets assets=name->{
                try(BufferedReader input=new BufferedReader(new InputStreamReader(
                        getAssets().open("router/"+name),StandardCharsets.UTF_8))){
                    return input.lines().collect(java.util.stream.Collectors.joining("\n"));
                }
            };
            creator=RouterAdapters.guarded(assets,assets.read("zte_create.js"));
            reader=RouterAdapters.compose(assets);
        } catch (IOException ex) {
            status.setText("Leitor indisponível.");
            return;
        }
        network = getSystemService(ConnectivityManager.class);
        network.registerDefaultNetworkCallback(watch);
        WebView.setWebContentsDebuggingEnabled(false);
        // A recriação da Activity não deve invalidar a sessão do painel.
        ready = true;
    }


    private LinearLayout row() {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        return line;
    }
    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0,-2,1); }
    private Button action(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(primary ? TEAL : MUTED);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setMinWidth(dp(48));
        b.setMinimumWidth(dp(48));
        b.setMinimumHeight(dp(48));
        b.setPadding(dp(12),0,dp(12),0);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x221687ff), rounded(primary?PANEL:0x00000000), null));
        return b;
    }
    private void attachIcon(Button button,int resource,int color,int size) {
        android.graphics.drawable.Drawable icon = getDrawable(resource);
        if (icon==null) return;
        icon=icon.mutate();
        icon.setTint(color);
        icon.setBounds(0,0,dp(size),dp(size));
        button.setCompoundDrawablesRelative(icon,null,null,null);
        button.setCompoundDrawablePadding(dp(5));
    }
    private Button headerAction(String title,int resource) {
        Button button=action(title,false);
        button.setTextSize(13);
        button.setTextColor(TEAL);
        button.setTypeface(Typeface.DEFAULT,Typeface.NORMAL);
        button.setPadding(dp(8),0,dp(8),0);
        // Ações secundárias: texto e ícone, sem moldura, com feedback de toque.
        button.setBackgroundTintList(null);
        button.setStateListAnimator(null);
        button.setElevation(0);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x331687ff),null,rounded(0xffffffff)));
        button.setMinimumHeight(dp(48));
        attachIcon(button,resource,TEAL,18);
        return button;
    }
    private void confirmForgetLogin() {
        if (session.screen != Session.Screen.LOGIN) return;
        new android.app.AlertDialog.Builder(this)
            .setTitle("Esquecer login salvo?")
            .setMessage("Remove os logins de roteadores salvos neste aplicativo. Se você usou um gerenciador de senhas do Android, remova a entrada também nele.")
            .setPositiveButton("Esquecer",(dialog,which)->{
                getPreferences(0).edit().remove("autofill").apply();
                vault.clear();
                clearPendingLogin();
                signOut();
            })
            .setNegativeButton("Cancelar",null).show();
    }

    private String currentWifiId() {
        return wifi() ? wifiIdentity(pinnedNetwork) : null;
    }
    private String wifiIdentity(Network candidate) {
        if (candidate==null || !candidate.equals(supportedNetwork()) ||
                checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return null;
        try {
            android.net.wifi.WifiManager manager = (android.net.wifi.WifiManager)
                getApplicationContext().getSystemService(WIFI_SERVICE);
            android.net.wifi.WifiInfo info = manager == null ? null : manager.getConnectionInfo();
            String identity=info == null ? null : LoginVault.networkId(info.getSSID(),info.getBSSID());
            String gateway=gatewayFor(candidate);
            if (identity==null || gateway==null) return null;
            // Preserve previous saved .1.1 logins; another origin gets a distinct vault key.
            return RouterScope.LEGACY_VAULT_GATEWAY.equals(gateway)?identity:identity+"|"+gateway;
        } catch (RuntimeException e) { return null; }
    }

    private void askToSaveLogin() {
        if (!active || !nativeLogin || loginAttemptAt!=0 || web==null ||
                session.screen!=Session.Screen.LOGIN || !wifi()) return;
        if (loginView.user.getText().length()==0 && loginView.password.getText().length()==0 && tpLinkReadOnly) {
            // TP-Link automatic submission is intentionally disabled. Reuse the
            // encrypted credential only on the explicitly tapped native Entrar
            // action, for the same verified Wi-Fi/network and exact model form.
            String networkId=currentWifiId();
            JSONObject saved=vault.load(networkId);
            if (saved!=null) {
                submitLogin(saved,networkId,false);
                return;
            }
        }
        if (loginView.user.getText().length()==0 || loginView.password.getText().length()==0) {
            loginView.showMessage("Preencha o usuário e a senha.",true);
            return;
        }
        // The only entry action invokes the router form; remembering is optional.
        final Network requested=pinnedNetwork;
        android.app.AlertDialog prompt=new android.app.AlertDialog.Builder(this,
            dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Salvar login?")
            .setMessage("Deseja lembrar este login no celular? A senha será criptografada. Para reconhecer seu Wi-Fi, o Android pode pedir localização precisa. Nenhuma localização será enviada.")
            .setPositiveButton("Salvar e entrar",(d,w)->{
                if (!requested.equals(pinnedNetwork) || !wifi() || !nativeLogin) return;
                if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                        ==android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    enterNativeLogin(true);
                } else {
                    awaitingSavePermission=requested;
                    permissionResolved=false;
                    savePermissionGranted=false;
                    requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION,
                        android.Manifest.permission.ACCESS_FINE_LOCATION},WIFI_ID_PERMISSION);
                }
            })
            .setNegativeButton("Só entrar",(d,w)->{
                if (requested.equals(pinnedNetwork) && wifi()) enterNativeLogin(false);
            }).show();
        prompt.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setTextColor(TEAL);
        prompt.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).setTextColor(TEAL);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(code,permissions,result);
        if (code==WIFI_ID_PERMISSION) {
            savePermissionGranted=checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                ==android.content.pm.PackageManager.PERMISSION_GRANTED;
            permissionResolved=true;
            resumeSaveAfterPermission();
        }
    }
    private void resumeSaveAfterPermission() {
        if (!permissionResolved || !active || awaitingSavePermission==null ||
                session.screen!=Session.Screen.LOGIN || !loginPainted) return;
        Network requested=awaitingSavePermission;
        boolean save=savePermissionGranted;
        awaitingSavePermission=null;
        permissionResolved=savePermissionGranted=false;
        if (requested.equals(pinnedNetwork) && wifi() && nativeLogin) enterNativeLogin(save);
        else loginView.clear();
    }
    private void enterNativeLogin(boolean save) {
        if (!nativeLogin || !active || web==null || !wifi() ||
                session.screen!=Session.Screen.LOGIN || loginAttemptAt!=0) return;
        String user=loginView.user.getText().toString();
        String password=loginView.password.getText().toString();
        if (user.isEmpty() || password.isEmpty()) {
            loginView.showMessage("Preencha o usuário e a senha.",true);
            return;
        }
        try {
            JSONObject credentials=new JSONObject().put("usuario",user).put("senha",password);
            String id=save?currentWifiId():null;
            if (save && id==null)
                Toast.makeText(this,"Wi-Fi não identificado. Entrando sem salvar.",Toast.LENGTH_SHORT).show();
            if (id!=null) {
                pendingLogin=credentials;pendingNetwork=id;pendingLoginAt=SystemClock.elapsedRealtime();
            }
            submitLogin(credentials,id,false);
        } catch (JSONException ignored) {
            clearPendingLogin();
        }
    }
    private void submitLogin(JSONObject credentials,String networkId,boolean auto) {
        if (web==null || !active || !nativeLogin || !wifi() ||
                session.screen!=Session.Screen.LOGIN || loginAttemptAt!=0 ||
                ((auto || networkId!=null) && (networkId==null || !networkId.equals(currentWifiId())))) {
            clearPendingLogin();return;
        }
        final int token=epoch;
        final Network requested=pinnedNetwork;
        try {
            // Explicit native input is forwarded to the original, verified form.
            // No bridge, no alternate endpoint, no password in logs or persistent state.
            JSONObject request=new JSONObject().put("mode",auto?"submit":"native").put("auto",auto)
                .put("usuario",credentials.getString("usuario")).put("senha",credentials.getString("senha"));
            loginAttemptAt=SystemClock.elapsedRealtime();
            protectScreenForRelease();
            autoTried=true;
            loginView.showMessage("",false);
            loginView.setBusy(true);
            loginView.password.setText("");
            android.view.inputmethod.InputMethodManager keyboard=getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (keyboard!=null && loginView.getWindowToken()!=null)
                keyboard.hideSoftInputFromWindow(loginView.getWindowToken(),0);
            web.evaluateJavascript(reader+"(0,null,null,0,"+request+")",raw->{
                if (epoch!=token || !active || web==null || !requested.equals(pinnedNetwork) || !wifi()) return;
                String type="",reason="";
                try {JSONObject result=new JSONObject(raw);type=result.optString("tipo");reason=result.optString("motivo");}
                catch (JSONException | NullPointerException ignored) {}
                if (!"login_enviado".equals(type)) {
                    clearPendingLogin();
                    loginAttemptAt=0;
                    loginView.setBusy(false);
                    qaRouterDiagnostic("login-refused",reason);
                    if ("login_inseguro".equals(type)) showVendorFallback();
                    else loginView.showMessage("Não foi possível entrar. Confira os dados.",true);
                }
            });
        } catch (JSONException ignored) {
            clearPendingLogin();loginAttemptAt=0;loginView.setBusy(false);
        }
    }
    private void trySavedLogin() {
        if (tpLinkReadOnly || autoTried || pendingLogin!=null || !active || web==null || !nativeLogin ||
                session.screen!=Session.Screen.LOGIN || loginView.user.getText().length()!=0 ||
                loginView.password.getText().length()!=0) return;
        String networkId=currentWifiId();
        if (networkId==null) return;
        JSONObject login=vault.loadForAutomaticLogin(networkId);
        if (login==null) return;
        submitLogin(login,networkId,true);
    }
    private void clearPendingLogin() {
        pendingLogin=null;
        pendingNetwork=null;
        pendingLoginAt=0;
    }
    private void confirmSavedLogin() {
        if (pendingLogin!=null && pendingNetwork!=null &&
                pendingNetwork.equals(currentWifiId()) && SystemClock.elapsedRealtime()-pendingLoginAt<30_000L) {
            boolean saved=vault.save(pendingNetwork,pendingLogin);
            Toast.makeText(this,saved?"Login salvo neste Wi-Fi":"Não foi possível salvar o login.",Toast.LENGTH_LONG).show();
        }
        vault.resumeAutomaticLogin(currentWifiId());
        clearPendingLogin();
        autoTried=false;
        loginAttemptAt=0;
        loginView.clear();
    }

    // Only adapter-controlled, fixed codes; do not log raw WebView content.
    private void qaRouterDiagnostic(String stage, String reason) {
        if (BuildConfig.QA_ALL_SCREEN_CAPTURE) {
            String safe=reason!=null && reason.matches("(?:TP_|ZTE_CREATE_)[A-Z_]{1,32}") ? reason : "UNCLASSIFIED";
            android.util.Log.i("WiFiLimitRouterQA",stage+" "+safe+" step="+step);
        }
    }

    private void paintLogin() {
        if (web==null || session.screen!=Session.Screen.LOGIN) return;
        loginPainted=false;nativeLogin=false;
        renderScreen();
        final int token=epoch;
        web.evaluateJavascript(reader+"(0,null,null,0,{mode:'probe'})",raw->{
            if (epoch!=token || web==null || session.screen!=Session.Screen.LOGIN || loginPainted) return;
            try {
                JSONObject result = new JSONObject(raw);
                nativeLogin="login_nativo".equals(result.optString("tipo"));
                if (!nativeLogin) qaRouterDiagnostic("login-probe",result.optString("motivo"));
                tpLinkReadOnly="TL-WR840N".equals(result.optString("modelo"));
                cards.configureReadOnlyRouter(tpLinkReadOnly);
            }
            catch (JSONException | NullPointerException ignored) {}
            if (!nativeLogin) {showVendorFallback();return;}
            loginPainted=true;
            renderScreen();
            if (tpLinkReadOnly && vault.hasSavedLogin(currentWifiId()))
                loginView.showMessage("Login salvo. Toque em Entrar.",false);
            resumeSaveAfterPermission();
            trySavedLogin();
        });
        handler.postDelayed(() -> {
            if (epoch==token && web!=null && session.screen==Session.Screen.LOGIN && !loginPainted)
                showVendorFallback();
        },1800);
    }
    private void showVendorFallback() {
        // Do not display or bypass unknown vendor authentication challenges.
        unsupportedLogin=true;
        nativeLogin=false;
        loginPainted=true;
        loginView.clear();
        cancelRead();
        clearPendingLogin();
        if (web!=null) web.stopLoading();
        session.error();
        renderScreen();
    }
    private void renderScreen() {
        boolean form = session.screen == Session.Screen.LOGIN && !manualPanel;
        boolean visibleForm=form && loginPainted;
        if (session.secure() || manualPanel) protectScreenForRelease();
        if (web != null) {
            web.setVisibility(View.INVISIBLE);
            web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        }
        loginLoading.setVisibility(form && !visibleForm ? View.VISIBLE : View.GONE);
        loginView.setVisibility(visibleForm && nativeLogin ? View.VISIBLE : View.GONE);
        if (visibleForm && nativeLogin) loginView.bringToFront();
        else if(form && !visibleForm) loginLoading.bringToFront();
        loginView.forget.setVisibility(visibleForm && nativeLogin && vault.hasSavedLogin()?View.VISIBLE:View.GONE);
        loginView.setBusy(loginAttemptAt!=0);
        screenTitle.setText(session.screen == Session.Screen.CARDS ? "Meu Wi-Fi" : "WiFi Limit");
        routerSubtitle.setText(form ? (session.expired ? "Sessão encerrada · entre novamente" : "Autenticação do roteador")
            : (observedAdapter==null ? "Roteador" : observedAdapter.manufacturer+" "+observedAdapter.model));
        routerSubtitle.setVisibility((form && (!nativeLogin || session.expired)) || session.screen==Session.Screen.CARDS ? View.VISIBLE : View.GONE);
        loginCredit.setVisibility(form ? View.VISIBLE : View.GONE);
        versionLabel.setVisibility(versionName.isEmpty() ? View.GONE : View.VISIBLE);
        tools.setVisibility(form || manualPanel ? View.GONE : View.VISIBLE);
        logout.setVisibility(form || manualPanel ? View.GONE : View.VISIBLE);
        refreshButton.setVisibility((session.showRefresh() || session.screen==Session.Screen.CARDS) ? View.VISIBLE : View.GONE);
        logout.setEnabled(!exiting);
        scroll.setVisibility(session.showSnapshot() && !manualPanel ? View.VISIBLE : View.GONE);
        boolean current = active && session.screen == Session.Screen.CARDS && wifi();
        // Only show the scoped IP when the current Wi-Fi route is verified;
        // RouterScope is the allowlist, supportedNetwork() verified actual route.
        routerIp.setText(current ? "IP: " + pinnedGateway : "IP indisponível");
        routerIp.setVisibility(!manualPanel && session.showSnapshot() ? View.VISIBLE : View.GONE);
        scroll.setAlpha(current ? 1f : 0.65f);
        cards.setInteractivity(current && !manualPanel,
            pendingVisual && reviewRule != null ? reviewRule.optString("ref") : null,
            pendingVisual && reviewRule != null && "desligado".equals(reviewRule.optString("estado")));
        manageRules.setVisibility(View.GONE);
        manageRules.setEnabled(reviewRule==null && active && wifi());
        unavailableView.setVisibility(unsupportedLogin ? View.VISIBLE : View.GONE);
        if (unsupportedLogin) {
            loginLoading.setVisibility(View.GONE); loginView.setVisibility(View.GONE);
            scroll.setVisibility(View.GONE); tools.setVisibility(View.GONE);
            logout.setVisibility(View.GONE); routerSubtitle.setVisibility(View.GONE);
            routerIp.setVisibility(View.GONE); loginCredit.setVisibility(View.GONE);
            screenTitle.setText("Meu Wi-Fi"); unavailableView.bringToFront();
        }
        boolean emptyPreview=mirrorTest && visibleForm && nativeLogin && loginAttemptAt==0 &&
            !loginView.hasPrivateInput();
        // Only this owner's explicit QA build may capture the native, authenticated device list.
        // The raw vendor panel and every authentication screen remain protected.
        boolean qaNative = BuildConfig.QA_SCREEN_CAPTURE && current && !manualPanel &&
                session.screen == Session.Screen.CARDS && loginAttemptAt == 0;
        if ((!session.secure() && !manualPanel && !cards.hasClients()) || emptyPreview || qaNative || BuildConfig.QA_ALL_SCREEN_CAPTURE)
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else protectScreenForRelease();
    }

    private void toggleManualPanel() {
        if (!active || web==null || !wifi() || reviewRule!=null) return;
        manualPanel = !manualPanel;
        cancelRead();
        if (manualPanel) renderScreen();
        else refresh(); // Never infer persisted state from the visible form.
    }

    private String installedVersion() {
        try { return getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { return ""; }
    }

    /** Generic gateway detection remains in the entry screen. Only this actual
     * Wi-Fi default route can use the legacy local HTTP adapter. */
    private Network supportedNetwork() {
        if (network==null) return null;
        try {
            Network n=network.getActiveNetwork();
            if (n==null) return null;
            NetworkCapabilities cap=network.getNetworkCapabilities(n);
            LinkProperties link=network.getLinkProperties(n);
            if (cap==null || link==null || !cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                !cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return null;
            String gateway=gatewayFor(n);
            return gateway!=null && RouterScope.supportsCandidate(gateway,
                android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(gateway))
                && n.equals(network.getActiveNetwork()) ? n : null;
        } catch (RuntimeException denied) { return null; }
    }
    private String gatewayFor(Network n) {
        if (network==null || n==null) return null;
        try {
            LinkProperties link=network.getLinkProperties(n);
            if (link==null) return null;
            java.util.ArrayList<String> routes=new java.util.ArrayList<>();
            for(RouteInfo route:link.getRoutes()) if(route.isDefaultRoute() && route.getGateway() instanceof java.net.Inet4Address)
                routes.add(route.getGateway().getHostAddress());
            return RouterScope.chooseGateway(routes);
        } catch (RuntimeException denied) { return null; }
    }
    private String controllerHint() {
        if(!wifi())return null;
        try {
            LinkProperties link=network.getLinkProperties(pinnedNetwork);
            if(link==null)return null;
            String address=null;
            for(LinkAddress item:link.getLinkAddresses()) if(item.getAddress() instanceof java.net.Inet4Address){
                if(address!=null)return null;
                address=item.getAddress().getHostAddress();
            }
            return wifi()?address:null;
        } catch(RuntimeException unavailable){return null;}
    }

    private boolean wifi() {
        Network n=supportedNetwork();
        return active && n!=null && n.equals(pinnedNetwork) && pinnedGateway!=null &&
            pinnedGateway.equals(gatewayFor(n)) && !clearingCookies;
    }
    private void invalidateNetwork() {
        invalidateNetwork(false);
    }
    private void invalidateNetwork(boolean preserveVerifiedLease) {
        if (!preserveVerifiedLease) COOKIE_LEASE.clear();
        awaitingSavePermission=null;
        permissionResolved=savePermissionGranted=false;
        loginAttemptAt=0;
        loginView.clear();
        pinnedNetwork=null;
        pinnedGateway=null;
        observedAdapter=null;
        tpLinkReadOnly=false;
        cards.configureReadOnlyRouter(false);
        manualPanel=false;
        clearPendingLogin();
        reviewRule=null;
        sent=false;
        pendingVisual=false;
        lastConfirmedRows=null;
        autoTried=false;
        session.exit();
        cards.clearRows();
        destroyPanel();
        // New connection always clears its isolated cookie jar before loading.
        status.setText("Conexão mudou. Confira o Wi-Fi autorizado.");
        renderScreen();
    }
    @Override protected void onResume() {
        super.onResume();
        active = true;
        if (web != null) web.onResume();
        if (ready && !exiting) {
            if (manualPanel && web!=null && wifi()) { renderScreen(); return; }
            if (web != null && wifi() && session.resumeForm()) {
                // Mantém a própria tela do ZTE enquanto o usuário consulta o gerenciador.
                retryDocument = false;
                renderScreen();
                if (!loginPainted) paintLogin();
                poll(epoch);
                resumeSaveAfterPermission();
            } else {
                refresh();
                returningWithSession = session.authenticated;
            }
        }
    }
    @Override protected void onPause() {
        active = false;
        if (awaitingSavePermission==null) {
            loginView.clear();
            loginAttemptAt=0;
        }
        restorePendingVisual();
        clearPendingLogin();
        reviewRule = null;
        cancelRead();
        session.pause();
        renderScreen();
        if (web != null) web.onPause();
        super.onPause();
    }
    @Override protected void onDestroy() {
        if (network != null) try { network.unregisterNetworkCallback(watch); } catch (RuntimeException ignored) {}
        // Do not clear authenticated cookies on Voltar or Activity recreation.
        // The isolated process never opens a WebView on a new network before
        // checking COOKIE_LEASE (or clearing all cookies).
        destroyPanel();
        pinnedNetwork=null;
        pinnedGateway=null;
        super.onDestroy();
    }
    private final RouterAdapters.Poll reads=new RouterAdapters.Poll();
    private String scanId;
    private void cancelRead() {
        scanId = null;
        epoch++;
        handler.removeCallbacksAndMessages(null);
        previous = null;
        samples = step = 0;
    }
    private void destroyPanel() {
        cancelRead();
        if (web == null) return;
        WebView old = web;
        web = null;
        stage.removeView(old);
        old.stopLoading();
        old.clearHistory();
        old.destroy();
    }
    private void signOut() {
        if (exiting) return;
        exiting = true;
        COOKIE_LEASE.clear();
        vault.suspendAutomaticLogin(currentWifiId());
        awaitingSavePermission=null;
        permissionResolved=savePermissionGranted=false;
        loginAttemptAt=0;
        loginView.clear();
        manualPanel=false;
        restorePendingVisual();
        clearPendingLogin();
        autoTried=true;
        lastConfirmedRows=null;
        reviewRule = null;
        session.exit();
        cards.clearRows();
        renderScreen();
        status.setText("Encerrando sessão…");
        destroyPanel();
        CookieManager.getInstance().removeAllCookies(done -> {
            CookieManager.getInstance().flush();
            if (isDestroyed() || isFinishing()) return;
            exiting = false;
            retryDocument = false;
            if (active) refresh();
        });
    }
    private void fail(String message) {
        manualPanel=false;
        restorePendingVisual();
        clearPendingLogin();
        reviewRule = null;
        cancelRead();
        session.error();
        loginAttemptAt=0;loginView.clear();
        renderScreen();
        status.setText(session.authenticated ? message+" Último estado exibido." : message);
    }
    private boolean allowed(Uri url) {
        return url != null && RouterScope.allowed(url.toString(),pinnedGateway);
    }

    private void refresh() {
        if (!ready || !active || exiting || clearingCookies) return;
        unsupportedLogin=false;
        manualPanel=false;
        Network candidate=supportedNetwork();
        String gateway=gatewayFor(candidate);
        if (candidate==null || gateway==null) {
            if (pinnedNetwork!=null || web!=null) invalidateNetwork();
            waitForWifi();
            return;
        }
        if (!candidate.equals(pinnedNetwork) || !gateway.equals(pinnedGateway)) {
            // Only a fresh Activity on the exact authenticated Android network
            // can reuse cookies. A live network change always clears them.
            boolean reuse = pinnedNetwork==null && web==null &&
                COOKIE_LEASE.matches(candidate.getNetworkHandle(), RouterScope.leaseIdentity(gateway,wifiIdentity(candidate)),SystemClock.elapsedRealtime());
            invalidateNetwork(reuse);
            pinnedNetwork=candidate;
            pinnedGateway=gateway;
            if (reuse) {
                returningWithSession=true;
                documentRetried=false;
                verifyAfterNavigation=false;
                retryDocument=false;
                startRead(); // authenticated state is proved again by the real router.
                return;
            }
            clearingCookies=true;
            session.begin();
            status.setText("Preparando conexão segura com o roteador…");
            renderScreen();
            CookieManager.getInstance().removeAllCookies(done -> {
                CookieManager.getInstance().flush();
                clearingCookies=false;
                if (isDestroyed() || isFinishing() || !active) return;
                if (!candidate.equals(supportedNetwork()) || !candidate.equals(pinnedNetwork) || !gateway.equals(pinnedGateway) || !gateway.equals(gatewayFor(candidate))) {
                    invalidateNetwork(); refresh(); return;
                }
                refresh();
            });
            return;
        }
        returningWithSession = false;
        documentRetried = false;
        verifyAfterNavigation = false;
        startRead();
    }

    private boolean canScanZte() {
        return observedAdapter != null && "ZTE".equals(observedAdapter.manufacturer) &&
            !tpLinkReadOnly && active && !exiting && !manualPanel && reviewRule==null &&
            web!=null && wifi() && session.authenticated;
    }

    private void startRead() { startRead(false); }

    private void startRead(boolean scan) { startRead(scan,false); }

    private void startRead(boolean scan, boolean acl) {
        cancelRead();
        readRetries = 0;
        scanRetries = 0;
        progressAt = SystemClock.elapsedRealtime();
        session.begin();
        renderScreen();
        if (!wifi()) {
            waitForWifi();
            return;
        }
        waitingForWifi = false;
        status.setText(reviewRule == null ? (session.authenticated ? "Atualizando regras…" : "Carregando regras…") :
                sent ? "Confirmando alteração…" : "Conferindo regra…");
        deadline = SystemClock.elapsedRealtime()+30000;
        if (web == null || retryDocument) {
            if (web == null) createPanel();
            retryDocument = false;
            int token = epoch;
            String home=RouterScope.home(pinnedGateway);
            if (home==null || !wifi()) { waitForWifi(); return; }
            web.loadUrl(home);
            // Aguarda o callback da navegação antes de consultar o DOM antigo.
            handler.postDelayed(() -> poll(token),450);
            return;
        }
        if (scan) {
            scanId = (acl ? "acl:" : "") + java.util.UUID.randomUUID().toString();
            step = 10;
            status.setText("Consultando aparelhos no roteador…");
        } else if (session.freshRead) step = -3;
        poll(epoch);
    }
    private void createPanel() {
        WebView view = new WebView(this);
        loginPainted=false;nativeLogin=false;
        view.setBackgroundColor(BG);
        web = view;
        stage.addView(view);
        view.setVisibility(View.INVISIBLE);
        view.setSaveEnabled(false);
        view.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        view.setOnLongClickListener(v -> true);
        WebSettings settings = view.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setGeolocationEnabled(false);
        settings.setDomStorageEnabled(false);
        settings.setSaveFormData(false);
        settings.setSavePassword(false);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(view,false);
        view.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage message) { return true; }
        });
        view.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return !wifi() || !allowed(req.getUrl());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                if (wifi() && allowed(req.getUrl())) return null;
                return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",
                    java.util.Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError err) {
                if (v == web && r.isForMainFrame() && active && !exiting) {
                    if (!wifi()) {
                        retryDocument = true;
                        if (!waitingForWifi) waitForWifi();
                        return;
                    }
                    if (!retryReadDocument()) {
                        retryDocument = true;
                        fail("Painel indisponível. Confira o Wi-Fi e atualize.");
                    }
                }
            }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse res) {
                if (v != web || !r.isForMainFrame() || !active || exiting || waitingForWifi) return;
                retryDocument = true;
                int code = res.getStatusCode();
                fail(code==401 || code==403 ? "Acesso recusado. Atualize para consultar o painel." :
                    "O painel não respondeu corretamente. Atualize.");
            }
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
                if (v != web || !active || exiting || waitingForWifi) return;
                retryDocument = false;
                loginPainted=false;nativeLogin=false;
                if (!wifi() || !allowed(Uri.parse(url))) {
                    v.stopLoading();
                    fail("Navegação bloqueada.");
                    return;
                }
                if (manualPanel) return; // Explicit manual UI never performs automated actions.
                if (reviewRule != null && sent) verifyAfterNavigation = true;
                reviewRule = null; // Referências não atravessam documentos.
                cancelRead();
                session.begin();
                renderScreen();
                progressAt = SystemClock.elapsedRealtime();
                deadline = SystemClock.elapsedRealtime()+30000;
                status.setText(verifyAfterNavigation ? "Consultando o novo estado…" : "Carregando painel…");
                poll(epoch);
            }
        });
    }

    private boolean retryReadDocument() {
        if (documentRetried || reviewRule != null || !active || exiting || !wifi()
                || session.screen == Session.Screen.LOGIN) return false;
        documentRetried = true;
        retryDocument = true;
        int token = ++epoch;
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(() -> {
            if (epoch==token && active && !exiting && retryDocument) startRead();
        },300);
        return true;
    }

    // Reabrir a lista é sempre leitura. Nunca voltar à etapa de envio.
    private boolean readAgain(int token) {
        if (token!=epoch || readRetries >= (reviewRule!=null && sent ? 5 : 2) || !wifi() || !active) return false;
        readRetries++;
        step = -3;
        samples = 0;
        previous = null;
        progressAt = SystemClock.elapsedRealtime();
        handler.postDelayed(() -> poll(token),(reviewRule!=null && sent ? 650L : 120L)*readRetries);
        return true;
    }

    private void poll(int token) {
        if (token != epoch || !active || web == null) return;
        if (!wifi()) { waitForWifi(); return; }
        if (session.screen != Session.Screen.LOGIN && SystemClock.elapsedRealtime()>deadline) {
            if (reviewRule != null) recoverToggle();
            else if (!retryReadDocument()) fail("Leitura incompleta. Confira a conexão e tente novamente.");
            return;
        }
        if (web.getProgress() < 100 && session.screen != Session.Screen.LOGIN) {
            handler.postDelayed(() -> poll(token),100);
            return;
        }
        String ref = reviewRule==null ? "null" : JSONObject.quote(reviewRule.optString("ref"));
        String scanArg = scanId == null ? "" : ",null,null," + JSONObject.quote(scanId)+","+token+","+JSONObject.quote(controllerHint());
        long ticket=reads.begin(token,step,scanId);
        web.evaluateJavascript(reader+"("+step+",null,"+ref+scanArg+")", raw -> {
            if (!reads.take(ticket,epoch,step,scanId) || token!=epoch || !active || web==null) return;
            if (!wifi()) { waitForWifi(); return; }
            try {
                JSONObject result = new JSONObject(raw);
                String type = result.getString("tipo");
                RouterAdapters.Profile profile=RouterAdapters.resolve(type,result.optString("hardware"),result.optString("firmware"));
                if(("lista".equals(type)||"tplink_lista".equals(type)) && result.optBoolean("identidadeConfirmada") &&
                        (profile==null || !profile.supports(RouterAdapters.Feature.INVENTORY) ||
                         (observedAdapter!=null && observedAdapter!=profile))) {
                    observedAdapter=null;
                    COOKIE_LEASE.clear();
                    cards.clearRows();
                    lastConfirmedRows=null;
                    session.exit();
                    showVendorFallback();
                    return;
                }
                if ("tplink_lista".equals(type)) {
                    if (!result.optBoolean("identidadeConfirmada") || reviewRule!=null || !wifi()) {
                        fail("Identidade do roteador não confirmada."); return;
                    }
                    samples=raw.equals(previous)?samples+1:1;
                    previous=raw;
                    if (samples>=3) {
                        JSONArray clients=result.getJSONArray("clientes");
                        TpLinkPreflight proof=scanId!=null && scanId.startsWith("acl:") ?
                            TpLinkPreflight.inspect(result,controllerHint()) : null;
                        if(token!=epoch)return;
                        if(!wifi()){waitForWifi();return;}
                        observedAdapter=profile;
                        tpLinkReadOnly=true;
                        cards.configureReadOnlyRouter(true);
                        // show() cancels polling and clears the step. Diagnose before it.
                        if(proof!=null && BuildConfig.QA_ALL_SCREEN_CAPTURE) {
                            qaRouterDiagnostic("preflight","TP_"+proof.reason.replace('-','_').toUpperCase(java.util.Locale.ROOT));
                            JSONObject evidence=result.optJSONObject("evidence");
                            qaRouterDiagnostic("inspection",TpLinkPreflight.stopCode(evidence));
                            for(String table:new String[]{"dhcp","wlan","wifiFilter","hosts","rules"}) {
                                android.util.Log.i("WiFiLimitRouterQA",table+" "+TpLinkPreflight.pageDiagnostic(evidence,table)+
                                    " step="+step+TpLinkPreflight.counts(evidence,table));
                            }
                        }
                        show(new JSONArray());
                        cards.setClients(clients,true);
                        if(proof!=null)cards.setTpSetup(proof.reason,proof.linked,proof.candidates,
                            proof.controllerCorrelated,TpLinkPreflight.filterOff(result));
                        cards.setAclReport(result.optString("acl"),result.optInt("matches",-1),result.optInt("visibleRules",-1));
                        status.setText("Dispositivos encontrados · somente leitura");
                        renderScreen();
                        return;
                    }
                    handler.postDelayed(() -> poll(token),120);
                    return;
                }
                boolean login = "login".equals(type);
                if (login) scanId = null;
                // The adapter owns its transition window. Generic 3.2 s retries
                // would restart the status page mid-scan and discard ACL context.
                if("aguarde".equals(type) && TpLinkPreflight.ownsWait(observedAdapter,scanId,step)){
                    samples=0;
                    previous=null;
                    if(SystemClock.elapsedRealtime()-progressAt>6500L){
                        qaRouterDiagnostic("inspection","TP_FRAME_TIMEOUT");
                        fail("Consulta incompleta. Atualize os aparelhos.");
                    } else handler.postDelayed(()->poll(token),120);
                    return;
                }
                // The ZTE scan owns its 7.5 s per-stage wait. Do not let the
                // generic 3.5 s rule refresh interrupt WLAN/LAN table loading.
                if ("aguarde".equals(type) && RouterAdapters.zteOwnsInventoryWait(observedAdapter,scanId,step,
                        SystemClock.elapsedRealtime()-progressAt)) {
                    samples=0; previous=null;
                    handler.postDelayed(()->poll(token),120);
                    return;
                }
                if (scanId != null && ("semClientes".equals(type) ||
                        (step >= 10 && "aguarde".equals(type) && SystemClock.elapsedRealtime()-progressAt>
                            (step<=16 ? 7500L : 3200L)))) {
                    step = -3;
                    progressAt = SystemClock.elapsedRealtime();
                    handler.postDelayed(() -> poll(token),120);
                    return;
                }
                if (loginAttemptAt!=0 && login && SystemClock.elapsedRealtime()-loginAttemptAt>=8_000L) {
                    loginAttemptAt=0;
                    clearPendingLogin();
                    loginView.setBusy(false);
                    loginView.showMessage("Não foi possível entrar. Confira o usuário e a senha.",true);
                }
                if (pendingLogin!=null) {
                    long waited=SystemClock.elapsedRealtime()-pendingLoginAt;
                    // A remaining login form means the attempted authentication has not
                    // succeeded. Drop the candidate rather than saving a rejected password.
                    if (waited>=30_000L || (login && waited>=8_000L)) clearPendingLogin();
                }
                if (session.screen != Session.Screen.LOGIN && session.form(login,web.getProgress()==100)) {
                    COOKIE_LEASE.clear();
                    cards.clearRows();
                    lastConfirmedRows=null;
                    pendingVisual=false;
                    returningWithSession = false;
                    if (reviewRule != null && sent) verifyAfterNavigation = true;
                    reviewRule = null;
                    retryDocument = false;
                    step = 0;
                    status.setText(session.expired ? "O roteador solicitou novo login." : "Entrar no painel do roteador");
                    loginPainted=false;
                    renderScreen();
                    paintLogin();
                } else if (!login && session.screen == Session.Screen.LOGIN) {
                    web.getSettings().setUseWideViewPort(true);
                    web.getSettings().setLoadWithOverviewMode(true);
                    session.begin();
                    renderScreen();
                    progressAt = SystemClock.elapsedRealtime();
                    deadline = SystemClock.elapsedRealtime()+30000;
                    status.setText("Consultando regras…");
                }
                if ("incompativel".equals(type)) {
                    qaRouterDiagnostic("read-refused",result.optString("motivo"));
                    // A snapshot from an earlier compatible model is no longer evidence.
                    COOKIE_LEASE.clear();
                    cards.clearRows();
                    lastConfirmedRows=null;
                    pendingVisual=false;
                    session.exit();
                    showVendorFallback();
                    return;
                }
                if ("passo".equals(type)) {
                    step = result.getInt("numero");
                    progressAt = SystemClock.elapsedRealtime();
                }
                if ("aguarde".equals(type) && session.screen != Session.Screen.LOGIN) {
                    long stalled = SystemClock.elapsedRealtime()-progressAt;
                    if (stalled > (step<0 ? ROUTE_TIMEOUT : 3500L) && readAgain(token)) return;
                    if (stalled > (returningWithSession ? RETURN_TIMEOUT : 3500L) &&
                            retryReadDocument()) return;
                }
                if ("lista".equals(type) && !result.optBoolean("identidadeConfirmada",false)) {
                    // Partial document / logged-out panel; do not treat it as authenticated.
                    samples=0;
                    previous=null;
                    handler.postDelayed(() -> poll(token),120);
                    return;
                }
                if ("lista".equals(type) || "ambiguo".equals(type)) {
                    samples = raw.equals(previous) ? samples+1 : 1;
                    previous = raw;
                    boolean empty = "lista".equals(type) && result.getJSONArray("regras").length()==0;
                    if (samples >= (empty ? 12 : 3)) {
                        if (Session.retryRead(empty,reviewRule!=null,sent,false,readRetries)
                                && readAgain(token)) return;
                        if ("ambiguo".equals(type)) fail("Identificação ambígua. Tente atualizar.");
                        else {
                            observedAdapter=profile;
                            JSONArray rows = result.getJSONArray("regras");
                            if (reviewRule == null) {
                                boolean requested = scanId != null;
                                JSONArray clients = result.optJSONArray("clientes");
                                boolean partial = clients == null || result.optBoolean("parcial");
                                boolean controllerMissing = result.has("controllerSeen") && !result.optBoolean("controllerSeen");
                                if (requested && "ZTE".equals(profile.manufacturer)) {
                                    if (BuildConfig.QA_ALL_SCREEN_CAPTURE) android.util.Log.i("WiFiLimitRouterQA",
                                        "ZTE scan="+scanRetries+" clients="+(clients==null?0:clients.length())+
                                        " partial="+partial+" controllerMissing="+controllerMissing);
                                    // One bounded, fresh traversal for a partial ZTE result. Never
                                    // repeat any write and never reuse previous opaque picks.
                                    if (partial && scanRetries++==0 && wifi()) {
                                        scanId=java.util.UUID.randomUUID().toString();
                                        step=10; samples=0; previous=null;
                                        deadline=SystemClock.elapsedRealtime()+30000;
                                        progressAt=SystemClock.elapsedRealtime();
                                        status.setText("Verificando aparelhos novamente…");
                                        handler.postDelayed(()->poll(token),120);
                                        return;
                                    }
                                }
                                show(rows);
                                String routerClock=result.optString("routerClock");
                                String clockWarning=RouterAdapters.routerClockWarning(routerClock,java.time.LocalDateTime.now());
                                if ("ZTE".equals(profile.manufacturer)) {
                                    if (BuildConfig.QA_ALL_SCREEN_CAPTURE) android.util.Log.i("WiFiLimitRouterQA",
                                        "ZTE clockPresent="+!routerClock.isEmpty()+" clockWarning="+!clockWarning.isEmpty());
                                    if (BuildConfig.QA_ALL_SCREEN_CAPTURE) {
                                        for (int i=0;i<rows.length();i++) {
                                            String code=rows.optJSONObject(i)==null ? "" : rows.optJSONObject(i).optString("periodoCodigo");
                                            if (code.matches("FORMATO|FAIXA|EXTREMOS_IGUAIS|TODOS_SEM_MARCAS|SEM_DIAS|INTEGRAL|AGENDADO|SEM_REFERENCIA"))
                                                android.util.Log.i("WiFiLimitRouterQA","ZTE schedule index="+i+" code="+code);
                                        }
                                    }
                                    if (routerClock.isEmpty()) clockWarning="Relógio do roteador não confirmado. Confira antes de agendar.";
                                }
                                cards.noteRouterClock(clockWarning);
                                if (requested) {
                                    cards.setClients(clients,partial);
                                    cards.noteControllerMissing(controllerMissing);
                                    status.setText(partial ? "Consulta de aparelhos incompleta" : "Consulta local concluída");
                                    renderScreen();
                                }
                                if (verifyAfterNavigation) {
                                    verifyAfterNavigation = false;
                                    Toast.makeText(this,"Lista atualizada. Confira o estado da regra.",Toast.LENGTH_LONG).show();
                                }
                                // The main screen is the list of all devices, not just pre-existing rules.
                                // One automatic read-only scan for each newly authenticated ZTE session.
                                if (session.requestInitialInventory(canScanZte(), requested)) startRead(true);
                            } else checkOperation(rows,token);
                        }
                        return;
                    }
                } else { samples=0; previous=null; }
            } catch (JSONException | NullPointerException ignored) {
                session.form(false,false);
                samples=0;
                previous=null;
            }
            handler.postDelayed(() -> poll(token),session.screen==Session.Screen.LOGIN ? 300 : 120);
        });
    }

    // Creating a disabled rule is separate from both polling and the existing toggle.
    private void createDisabled(String ref, String name, int mask, int start, int end) {
        if (observedAdapter==null || !observedAdapter.supports(RouterAdapters.Feature.MANUAL) ||
                tpLinkReadOnly || !active || exiting || manualPanel || reviewRule != null || web == null || !wifi()
                || !cards.hasClients() || session.screen != Session.Screen.CARDS) return;
        JSONObject request = new JSONObject();
        try {
            request.put("ref",ref).put("name",name).put("mask",mask).put("start",start).put("end",end);
        } catch (JSONException invalid) { return; }
        beginRuleSchedule(request, false);
    }

    private void editDisabledSchedule(String ref, int mask, int start, int end) {
        if (!BuildConfig.QA_ALL_SCREEN_CAPTURE || !canScanZte() || session.screen != Session.Screen.CARDS
                || ref == null || ref.isEmpty()) return;
        JSONObject request = new JSONObject();
        try {
            request.put("mode","edit").put("ref",ref).put("mask",mask).put("start",start).put("end",end);
        } catch (JSONException invalid) { return; }
        beginRuleSchedule(request,true);
    }

    private void beginRuleSchedule(JSONObject request, boolean edit) {
        cancelRead();
        int token = epoch;
        session.begin();
        renderScreen();
        editingSchedule=edit;
        status.setText(edit ? "Conferindo horário e regra…" : "Conferindo aparelho e regras…");
        creationSubmitted=false;
        handler.postDelayed(() -> { if(token==epoch) { qaRouterDiagnostic("create","ZTE_CREATE_TIMEOUT"); finishCreation(token,false); } },50000);
        advanceCreation(token,JSONObject.quote(java.util.UUID.randomUUID().toString()),request.toString());
    }

    private void advanceCreation(int token, String nonce, String initial) {
        if (token!=epoch || !active || exiting || manualPanel || web==null) return;
        if (!wifi()) { qaRouterDiagnostic("create","ZTE_CREATE_WEB_BUSY"); finishCreation(token,false); return; }
        if (web.getProgress()!=100) {
            handler.postDelayed(() -> advanceCreation(token,nonce,initial),200);
            return;
        }
        web.evaluateJavascript(creator+"("+nonce+","+initial+")",raw -> {
            if (token!=epoch || !active || exiting || web==null) return;
            String phase;
            try {
                JSONObject reply=new JSONObject(raw);
                phase=reply.optString("tipo");
                if ("unconfirmed".equals(phase)) qaRouterDiagnostic("create",reply.optString("reason"));
            }
            catch (JSONException | NullPointerException e) { phase = ""; }
            if ("sent".equals(phase)) { creationSubmitted=true; qaRouterDiagnostic("create","ZTE_CREATE_SENT"); status.setText("Conferindo a gravação no roteador…"); }
            if ("confirmed".equals(phase)) qaRouterDiagnostic("create","ZTE_CREATE_CONFIRMED");
            if ("wait".equals(phase) || "sent".equals(phase)) {
                // Never resubmit the initial request, even after a delayed callback.
                handler.postDelayed(() -> advanceCreation(token,nonce,"null"),200);
            } else finishCreation(token,"confirmed".equals(phase) && wifi());
        });
    }

    private void finishCreation(int token, boolean confirmed) {
        if (token!=epoch || !active || exiting) return;
        cancelRead();
        Toast.makeText(this,confirmed ? (editingSchedule ? "Horário salvo. Regra desativada." : "Regra criada desativada.") : creationSubmitted ?
            "Gravação enviada. Confira a lista antes de repetir." :
            (editingSchedule ? "Horário não confirmado. Atualize antes de repetir." : "Criação não confirmada. Atualize antes de repetir."),Toast.LENGTH_LONG).show();
        creationSubmitted=false;
        editingSchedule=false;
        if (canScanZte()) startRead(true);
        else refresh();
    }

    private boolean onRuleToggle(JSONObject rule, boolean desired) {
        if(observedAdapter==null || !observedAdapter.supports(RouterAdapters.Feature.MANUAL))return false;
        if (tpLinkReadOnly || !active || exiting || manualPanel || reviewRule != null || web == null || !wifi()
                || session.screen != Session.Screen.CARDS || rule.optBoolean("duplicada")
                || rule.optString("ref").isEmpty() || !"internet".equals(rule.optString("tipo"))
                || !(desired ? "desligado" : "ligado").equals(rule.optString("estado"))) return false;
        reviewRule = rule;
        sent = false;
        pendingVisual=true;
        cards.setInteractivity(false,rule.optString("ref"),desired);
        refresh();
        return true;
    }

    private void checkOperation(JSONArray rows, int token) throws JSONException {
        JSONObject target = null;
        for (int i=0;i<rows.length();i++) {
            JSONObject candidate = rows.getJSONObject(i);
            if (reviewRule.getString("ref").equals(candidate.optString("ref"))) {
                if (target != null) { fail("Regra ambígua. Atualize."); return; }
                target = candidate;
            }
        }
        String before = reviewRule.getString("estado");
        String after = "ligado".equals(before) ? "desligado" : "ligado";
        if (step==3 && Session.retryRead(false,true,sent,
                target==null || before.equals(target.optString("estado")),readRetries)
                && readAgain(token)) return;
        if (!wifi()) {
            waitForWifi();
            return;
        }
        if (step!=3 || target==null ||
                !(sent ? after : before).equals(target.optString("estado"))) {
            reviewRule = null;
            show(rows);
            Toast.makeText(this,"Alteração não confirmada. Lista atualizada.",Toast.LENGTH_LONG).show();
            if (canScanZte()) startRead(true);
            return;
        }
        if (sent) {
            reviewRule = null;
            show(rows);
            String period=target.optString("periodo");
            String label="desligado".equals(after) ? "Desbloqueado" :
                "integral".equals(period) ? "Bloqueado" :
                "agendado".equals(period) ? "Agendado" : "Horário não confirmado";
            Toast.makeText(this,label,Toast.LENGTH_SHORT).show();
            if (canScanZte()) startRead(true);
            return;
        }
        status.setText("Conferindo a regra…");
        handler.postDelayed(() -> {
            if (epoch==token) recoverToggle();
        },12000);
        runOnce(token,"abrir");
    }

    // A escrita não faz parte do ciclo de consulta. Cada callback pertence a
    // uma operação, cancelada ao pausar, navegar, sair ou perder a rede.
    private void runOnce(int token, String phase) {
        boolean apply = phase.equals("aplicar");
        if (epoch!=token || reviewRule==null || !active || exiting || web==null || sent) return;
        if (!wifi() || web.getProgress()!=100) {
            recoverToggle();
            return;
        }
        JSONObject request = new JSONObject();
        try {
            request.put("ref",reviewRule.getString("ref"));
            request.put("esperado",reviewRule.getString("estado"));
            request.put("fase",phase);
        } catch (JSONException e) { fail("Regra indisponível."); return; }
        if (apply) {
            sent = true;
            status.setText("Aguardando confirmação…");
        }
        web.evaluateJavascript(reader+"(0,"+request+")", raw -> {
            if (epoch!=token || !active || web==null || reviewRule==null) return;
            String result;
            try { result = new JSONObject(raw).optString("tipo"); }
            catch (JSONException | NullPointerException e) { result = ""; }
            if ("pronto".equals(phase)) {
                if ("aguarde".equals(result)) {
                    handler.postDelayed(() -> runOnce(token,"pronto"),80);
                    return;
                }
                if ("pronto".equals(result)) {
                    runOnce(token,"aplicar");
                    return;
                }
            }
            if (!(apply ? "enviado" : "aberto").equals(result)) {
                recoverToggle();
                return;
            }
            if (!apply) handler.postDelayed(() -> runOnce(token,"pronto"),80);
            else handler.postDelayed(() -> {
                if (epoch==token && active && reviewRule!=null && sent) refresh();
            },350);
        });
    }

    private void recoverToggle() {
        reviewRule = null;
        // Só consulta: a operação anterior nunca é reenviada.
        if (canScanZte()) startRead(true);
        else refresh();
        verifyAfterNavigation = true;
    }

    private GradientDrawable neonShape(int fill, int stroke, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0) shape.setStroke(dp(1),stroke);
        return shape;
    }

    private void restorePendingVisual() {
        if (!pendingVisual) return;
        pendingVisual=false;
        if (lastConfirmedRows!=null) {
            try { renderRows(lastConfirmedRows); }
            catch (JSONException ignored) { cards.clearRows(); }
        }
    }

    private void show(JSONArray rows) throws JSONException {
        cancelRead();
        retryDocument = false;
        returningWithSession = false;
        pendingVisual=false;
        lastConfirmedRows=rows;
        renderRows(rows);
        session.cards();
        if (wifi()) {
            COOKIE_LEASE.confirm(pinnedNetwork.getNetworkHandle(),RouterScope.leaseIdentity(pinnedGateway,currentWifiId()),SystemClock.elapsedRealtime());
        }
        confirmSavedLogin();
        renderScreen();
    }

    private void renderRows(JSONArray rows) throws JSONException {
        cards.setRows(rows);
        scroll.scrollTo(0,0);
        int count = rows.length();
        status.setText(count == 0 ? "Nenhuma regra cadastrada" : "Regras do roteador");
    }
}
