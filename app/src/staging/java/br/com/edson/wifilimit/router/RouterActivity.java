package br.com.edson.wifilimit.router;

import androidx.activity.ComponentActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import br.com.edson.wifilimit.R;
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
    private static final String HOME = RouterScope.HOME;
    private static final RouterSessionLease COOKIE_LEASE = new RouterSessionLease();
    private int INK=0xfff8fbff, TEAL=0xff28caff, MUTED=0xffaab7c8, BG=0xff030406, PANEL=0xff0d131c;
    private boolean dark=true, manualPanel;
    private Button manageRules;
    private volatile Network pinnedNetwork;
    private volatile boolean clearingCookies;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status;
    private RouterCardsView cards;
    private ScrollView scroll;
    private FrameLayout stage;
    private WebView web;
    private String reader, previous;
    private int step, epoch, samples;
    private long deadline, progressAt;
    private int readRetries;
    private boolean documentRetried, verifyAfterNavigation;
    private boolean returningWithSession;
    private static final long RETURN_TIMEOUT = 12_000L;
    private static final long ROUTE_TIMEOUT = 1200L;
    private boolean waitingForWifi;
    private boolean ready, retryDocument, exiting;
    private volatile boolean active;
    private JSONObject reviewRule;
    private boolean sent;
    private final Session session = new Session();
    private LinearLayout loginOptions;
    private boolean rememberLogin, originalLogin, loginPainted;
    private LoginVault vault;
    private Button rememberAction;
    private JSONObject pendingLogin;
    private String pendingNetwork;
    private long pendingLoginAt;
    private boolean autoTried;
    private Network awaitingSavePermission;
    private boolean savePermissionGranted;
    private static final int WIFI_ID_PERMISSION = 41;
    private JSONArray lastConfirmedRows;
    private boolean pendingVisual;
    private Button loginAppearance;
    private LinearLayout tools;
    private TextView routerSubtitle, versionLabel, loginCredit, loginLoading;
    private String versionName;
    private Button refreshButton, logout;
    private android.view.autofill.AutofillManager autofill;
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
        if (candidate == null || !candidate.equals(pinnedNetwork)) {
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
    @Override public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        // Dedicated non-exported router process has its own WebView cookie jar on API 28+.
        if (Build.VERSION.SDK_INT >= 28) {
            try { WebView.setDataDirectorySuffix("wifilimit_router"); }
            catch (IllegalStateException ignored) { /* Already initialized in this process. */ }
        }
        dark = getIntent().getBooleanExtra("dark",true);
        if (!dark) { INK=0xff10233e; TEAL=0xff0869ee; MUTED=0xff52647b; BG=0xfff8fbff; PANEL=0xffedf3f9; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));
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
        icon.setImageResource(R.drawable.ic_wifilimit);
        header.addView(icon,dp(38),dp(38));
        TextView title = label("WiFi Limit",19,INK,true);
        title.setPadding(dp(8),0,0,0);
        header.addView(title,weight());
        logout = headerAction("Sair",R.drawable.ic_pure_logout);
        logout.setOnClickListener(v -> signOut());
        LinearLayout.LayoutParams logoutParams = new LinearLayout.LayoutParams(-2,-2);
        logoutParams.rightMargin=dp(6);
        header.addView(logout,logoutParams);
        Button back=headerAction("Voltar",R.drawable.ic_pure_back);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        root.addView(header);
        routerSubtitle = label("Wi-Fi de casa · ZTE F670L",13,TEAL,false);
        routerSubtitle.setPadding(0,dp(5),0,dp(5));
        routerSubtitle.setVisibility(View.GONE);
        root.addView(routerSubtitle);
        tools = row();
        status = label("Preparando…",14,MUTED,false);
        status.setPadding(0,dp(8),dp(6),dp(8));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        tools.addView(status,weight());
        refreshButton = action("Atualizar",true);
        refreshButton.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x331687ff),
                neonShape(dark?0xff0c2b58:0xffdceaff,dark?0xff24619b:0xffb7d6ff,14),null));

        attachIcon(refreshButton,R.drawable.ic_pure_refresh,TEAL,18);
        refreshButton.setTypeface(Typeface.DEFAULT_BOLD);
        refreshButton.setOnClickListener(v -> refresh());
        tools.addView(refreshButton);
        tools.setPadding(0,dp(5),0,dp(14));
        root.addView(tools);
        manageRules=action("Gerenciar regras",true);
        manageRules.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x221687ff),
                neonShape(PANEL,dark?0xff1d2632:0xffdce5f1,14),null));
        manageRules.setOnClickListener(v -> toggleManualPanel());
        manageRules.setVisibility(View.GONE);
        LinearLayout.LayoutParams manageLayout = new LinearLayout.LayoutParams(-1,-2);
        manageLayout.bottomMargin = dp(10);
        root.addView(manageRules,manageLayout);
        versionName = installedVersion();
        versionLabel = label("v"+versionName,12,MUTED,false);
        versionLabel.setGravity(Gravity.CENTER);
        versionLabel.setPadding(0,dp(6),0,dp(8));
        autofill = getSystemService(android.view.autofill.AutofillManager.class);
        rememberLogin = getPreferences(0).getBoolean("autofill",false);
        vault = new LoginVault(this);
        stage = new FrameLayout(this);
        stage.setBackgroundColor(BG);
        root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        loginOptions = row();
        loginOptions.setGravity(Gravity.CENTER);
        loginOptions.setPadding(0,dp(7),0,dp(7));
        Button options = headerAction("Opções de login",R.drawable.ic_pure_key);
        options.setOnClickListener(v -> showLoginOptions());
        LinearLayout.LayoutParams optionsLayout=new LinearLayout.LayoutParams(0,-2,1);
        optionsLayout.rightMargin=dp(8);
        loginOptions.addView(options,optionsLayout);
        loginAppearance = action("Formulário original",false);
        loginAppearance.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x221687ff),
                neonShape(PANEL,dark?0xff1d2632:0xffdce5f1,12),null));
        loginAppearance.setTextColor(INK);
        loginAppearance.setTextSize(12);
        loginAppearance.setOnClickListener(v -> {
            originalLogin = !originalLogin;
            paintLogin();
        });
        loginOptions.addView(loginAppearance,new LinearLayout.LayoutParams(0,-2,1));
        loginOptions.setVisibility(View.GONE);
        root.addView(loginOptions);
        rememberAction = action("Entrar e lembrar senha",true);
        rememberAction.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x331687ff),
                neonShape(dark?0xff0c2b58:0xffdceaff,dark?0xff24619b:0xffb7d6ff,14),null));
        rememberAction.setTypeface(Typeface.DEFAULT_BOLD);
        rememberAction.setVisibility(View.GONE);
        rememberAction.setOnClickListener(v -> saveEnteredLogin());
        root.addView(rememberAction);
        cards = new RouterCardsView(this,dark);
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
        loginCredit = label("© Desenvolvido por Edson Meira",12,MUTED,false);
        loginCredit.setGravity(Gravity.CENTER);
        loginCredit.setPadding(0,dp(4),0,0);
        loginCredit.setVisibility(View.GONE);
        root.addView(loginCredit);
        root.addView(versionLabel);
        setContentView(root);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(!dark);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightNavigationBars(!dark);
        ViewCompat.requestApplyInsets(root);
        try (InputStream in = getAssets().open("router/zte_f670l.js");
             BufferedReader input = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            reader = input.lines().collect(java.util.stream.Collectors.joining("\n"));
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
        button.setTextSize(12);
        button.setTextColor(INK);
        button.setPadding(dp(8),0,dp(8),0);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x221687ff),
                neonShape(PANEL,dark?0xff1d2632:0xffdce5f1,12),null));
        attachIcon(button,resource,TEAL,15);
        return button;
    }
    private void showLoginOptions() {
        if (session.screen != Session.Screen.LOGIN) return;
        new android.app.AlertDialog.Builder(this)
            .setTitle("Opções de login")
            .setMultiChoiceItems(new String[]{"Usar preenchimento do Android"},
                    new boolean[]{rememberLogin},(dialog,which,enabled)-> {
                        rememberLogin=enabled;
                        getPreferences(0).edit().putBoolean("autofill",enabled).apply();
                        configureAutofill();
                        if (!enabled && autofill!=null) autofill.cancel();
                        if (enabled && (autofill==null || !autofill.isEnabled()))
                            Toast.makeText(this,"Ative um gerenciador local no preenchimento do Android.",Toast.LENGTH_LONG).show();
                    })
            .setPositiveButton("Fechar",null)
            .setNeutralButton("Esquecer login",(dialog,which)->{
                rememberLogin=false;
                getPreferences(0).edit().putBoolean("autofill",false).apply();
                if (autofill!=null) autofill.cancel();
                vault.clear();
                clearPendingLogin();
                Toast.makeText(this,"Remova também a entrada no seu gerenciador de senhas.",Toast.LENGTH_LONG).show();
                signOut();
            }).show();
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
            return info == null ? null : LoginVault.networkId(info.getSSID(),info.getBSSID());
        } catch (RuntimeException e) { return null; }
    }

    private void saveEnteredLogin() {
        if (!active || web==null || session.screen!=Session.Screen.LOGIN || !wifi()) return;
        if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            new android.app.AlertDialog.Builder(this).setTitle("Lembrar login neste Wi-Fi")
                .setMessage("A senha fica criptografada neste celular. O Android exige permissão de localização precisa para reconhecer o Wi-Fi autorizado e evitar preencher a senha em outra rede. Use apenas seu Wi-Fi de confiança; o painel do roteador usa HTTP local. Nenhuma localização é enviada.")
                .setPositiveButton("Continuar",(d,w)->{
                    awaitingSavePermission=pinnedNetwork;
                    savePermissionGranted=false;
                    requestPermissions(new String[]{
                        android.Manifest.permission.ACCESS_COARSE_LOCATION,
                        android.Manifest.permission.ACCESS_FINE_LOCATION},WIFI_ID_PERMISSION);
                })
                .setNegativeButton("Cancelar",null).show();
            return;
        }
        String networkId = currentWifiId();
        if (networkId==null) {
            Toast.makeText(this,"Não foi possível identificar este Wi-Fi. Confira a localização e a rede de casa.",Toast.LENGTH_LONG).show();
            return;
        }
        final int token=epoch;
        web.evaluateJavascript(reader+"(0,null,null,0,{mode:'capture'})",raw->{
            if (epoch!=token || !active || web==null || session.screen!=Session.Screen.LOGIN
                    || !networkId.equals(currentWifiId())) return;
            try {
                JSONObject captured=new JSONObject(raw);
                if (!"login_capturado".equals(captured.optString("tipo"))) {
                    Toast.makeText(this,"Preencha o usuário e a senha no formulário original.",Toast.LENGTH_LONG).show();
                    return;
                }
                pendingLogin=new JSONObject().put("usuario",captured.getString("usuario")).put("senha",captured.getString("senha"));
                pendingNetwork=networkId;
                pendingLoginAt=SystemClock.elapsedRealtime();
                autoTried=true;
                submitLogin(pendingLogin, networkId, false);
            } catch (JSONException | NullPointerException ignored) {
                clearPendingLogin();
            }
        });
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(code,permissions,result);
        if (code==WIFI_ID_PERMISSION) {
            savePermissionGranted=checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                ==android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (savePermissionGranted) resumeSaveAfterPermission();
            else {
                awaitingSavePermission=null;
                Toast.makeText(this,"Login manual continua disponível.",Toast.LENGTH_LONG).show();
            }
        }
    }
    private void resumeSaveAfterPermission() {
        if (!savePermissionGranted || !active || awaitingSavePermission==null) return;
        Network requested=awaitingSavePermission;
        awaitingSavePermission=null;
        savePermissionGranted=false;
        if (requested.equals(pinnedNetwork) && wifi() && session.screen==Session.Screen.LOGIN) {
            saveEnteredLogin();
        }
    }
    private void submitLogin(JSONObject credentials,String networkId,boolean auto) {
        if (web==null || !active || !networkId.equals(currentWifiId())
                || session.screen!=Session.Screen.LOGIN) return;
        int token=epoch;
        try {
            JSONObject request=new JSONObject().put("mode","submit").put("auto",auto)
                .put("usuario",credentials.getString("usuario")).put("senha",credentials.getString("senha"));
            web.evaluateJavascript(reader+"(0,null,null,0,"+request+")",raw->{
                if (epoch!=token || !active || web==null) return;
                try {
                    String type=new JSONObject(raw).optString("tipo");
                    if (!"login_enviado".equals(type) && !auto) {
                        clearPendingLogin();
                        Toast.makeText(this,"Não foi possível usar o formulário. Confira os dados.",Toast.LENGTH_LONG).show();
                    }
                } catch (JSONException | NullPointerException ignored) {}
            });
        } catch (JSONException ignored) { clearPendingLogin(); }
    }
    private void trySavedLogin() {
        if (autoTried || pendingLogin!=null || !active || web==null || session.screen!=Session.Screen.LOGIN) return;
        String networkId=currentWifiId();
        if (networkId==null) return;
        JSONObject login=vault.loadForAutomaticLogin(networkId);
        if (login==null) return;
        autoTried=true; // one attempt per login challenge; failed credentials never loop
        status.setText("Entrando com o login salvo…");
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
    }

    private void paintLogin() {
        if (web==null || session.screen != Session.Screen.LOGIN) return;
        loginPainted=false;
        renderScreen();
        web.getSettings().setUseWideViewPort(originalLogin);
        web.getSettings().setLoadWithOverviewMode(originalLogin);
        loginAppearance.setText(originalLogin ? "Visual do app" : "Formulário original");
        final int token=epoch;
        final boolean requestedOriginal=originalLogin;
        web.evaluateJavascript(reader+"(0,null,null,"+(requestedOriginal?-1:dark?1:2)+")",raw->{
            if (epoch!=token || web==null || session.screen!=Session.Screen.LOGIN ||
                    requestedOriginal!=originalLogin) return;
            try {
                if (!originalLogin && !new JSONObject(raw).optBoolean("tema")) {
                    web.getSettings().setUseWideViewPort(true);
                    web.getSettings().setLoadWithOverviewMode(true);
                    loginAppearance.setVisibility(View.GONE);
                } else loginAppearance.setVisibility(View.VISIBLE);
            } catch (JSONException | NullPointerException ignored) {
                web.getSettings().setUseWideViewPort(true);
                web.getSettings().setLoadWithOverviewMode(true);
            } finally {
                loginPainted=true;
                renderScreen();
            }
        });
        handler.postDelayed(() -> {
            if (epoch==token && web!=null && session.screen==Session.Screen.LOGIN &&
                    requestedOriginal==originalLogin && !loginPainted) {
                web.getSettings().setUseWideViewPort(true);
                web.getSettings().setLoadWithOverviewMode(true);
                loginPainted=true; // leave original form accessible even if theme callback stalls
                renderScreen();
            }
        },1800);
    }

    private void configureAutofill() {
        if (web == null) return;
        web.setImportantForAutofill(rememberLogin && session.screen == Session.Screen.LOGIN
            ? View.IMPORTANT_FOR_AUTOFILL_YES : View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
    }
    private void renderScreen() {
        boolean form = session.screen == Session.Screen.LOGIN && !manualPanel;
        boolean visibleForm=form && (loginPainted || originalLogin);
        if (session.secure() || manualPanel) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (web != null) {
            web.setVisibility(visibleForm || manualPanel ? View.VISIBLE : View.INVISIBLE);
            configureAutofill();
        }
        loginLoading.setVisibility(form && !visibleForm ? View.VISIBLE : View.GONE);
        loginOptions.setVisibility(visibleForm ? View.VISIBLE : View.GONE);
        rememberAction.setVisibility(visibleForm ? View.VISIBLE : View.GONE);
        routerSubtitle.setText(form ? (session.expired ? "Sessão encerrada · entre novamente" : "Acesso ao roteador")
            : "Wi-Fi de casa · ZTE F670L");
        routerSubtitle.setVisibility(form || session.screen==Session.Screen.CARDS ? View.VISIBLE : View.GONE);
        loginCredit.setVisibility(form ? View.VISIBLE : View.GONE);
        versionLabel.setVisibility(versionName.isEmpty() ? View.GONE : View.VISIBLE);
        tools.setVisibility(form || manualPanel ? View.GONE : View.VISIBLE);
        logout.setVisibility(form || manualPanel ? View.GONE : View.VISIBLE);
        refreshButton.setVisibility((session.showRefresh() || session.screen==Session.Screen.CARDS) ? View.VISIBLE : View.GONE);
        logout.setEnabled(!exiting);
        scroll.setVisibility(session.showSnapshot() && !manualPanel ? View.VISIBLE : View.GONE);
        boolean current = active && session.screen == Session.Screen.CARDS && wifi();
        scroll.setAlpha(current ? 1f : 0.65f);
        cards.setInteractivity(current && !manualPanel,
            pendingVisual && reviewRule != null ? reviewRule.optString("ref") : null,
            pendingVisual && reviewRule != null && "desligado".equals(reviewRule.optString("estado")));
        manageRules.setVisibility((manualPanel || session.screen==Session.Screen.CARDS) && wifi() ? View.VISIBLE : View.GONE);
        manageRules.setText(manualPanel ? "Voltar aos controles" : "Gerenciar regras");
        manageRules.setEnabled(reviewRule==null && active && wifi());
        if (!session.secure() && !manualPanel) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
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
            boolean gateway=false;
            for (RouteInfo route:link.getRoutes()) {
                if (route.isDefaultRoute() && route.getGateway() instanceof java.net.Inet4Address &&
                    RouterScope.supportsCandidate(route.getGateway().getHostAddress())) gateway=true;
            }
            return gateway && n.equals(network.getActiveNetwork()) ? n : null;
        } catch (RuntimeException denied) { return null; }
    }
    private boolean wifi() {
        Network n=supportedNetwork();
        return active && n!=null && n.equals(pinnedNetwork) && !clearingCookies;
    }
    private void invalidateNetwork() {
        invalidateNetwork(false);
    }
    private void invalidateNetwork(boolean preserveVerifiedLease) {
        if (!preserveVerifiedLease) COOKIE_LEASE.clear();
        awaitingSavePermission=null;
        savePermissionGranted=false;
        pinnedNetwork=null;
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
                if (!loginPainted && !originalLogin) paintLogin();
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
        super.onDestroy();
    }
    private void cancelRead() {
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
        savePermissionGranted=false;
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
        if (autofill != null) autofill.cancel();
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
        renderScreen();
        status.setText(session.authenticated ? message+" Último estado exibido." : message);
    }
    private static boolean allowed(Uri url) {
        return url != null && RouterScope.allowed(url.toString());
    }

    private void refresh() {
        if (!ready || !active || exiting || clearingCookies) return;
        manualPanel=false;
        Network candidate=supportedNetwork();
        if (candidate==null) {
            if (pinnedNetwork!=null || web!=null) invalidateNetwork();
            waitForWifi();
            return;
        }
        if (!candidate.equals(pinnedNetwork)) {
            // Only a fresh Activity on the exact authenticated Android network
            // can reuse cookies. A live network change always clears them.
            boolean reuse = pinnedNetwork==null && web==null &&
                COOKIE_LEASE.matches(candidate.getNetworkHandle(),wifiIdentity(candidate),SystemClock.elapsedRealtime());
            invalidateNetwork(reuse);
            pinnedNetwork=candidate;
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
                if (!candidate.equals(supportedNetwork()) || !candidate.equals(pinnedNetwork)) {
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

    private void startRead() {
        cancelRead();
        readRetries = 0;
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
            web.loadUrl(HOME);
            // Aguarda o callback da navegação antes de consultar o DOM antigo.
            handler.postDelayed(() -> poll(token),450);
            return;
        }
        if (session.freshRead) step = -3;
        poll(epoch);
    }
    private void createPanel() {
        WebView view = new WebView(this);
        loginPainted=false;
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
                loginPainted=false;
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
        web.evaluateJavascript(reader+"("+step+",null,"+ref+")", raw -> {
            if (token != epoch || !active || web == null) return;
            if (!wifi()) { waitForWifi(); return; }
            try {
                JSONObject result = new JSONObject(raw);
                String type = result.getString("tipo");
                boolean login = "login".equals(type);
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
                    trySavedLogin();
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
                    fail("Modelo ou firmware não compatível com este adaptador. Use o controle familiar.");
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
                if ("lista".equals(type) || "ambiguo".equals(type)) {
                    samples = raw.equals(previous) ? samples+1 : 1;
                    previous = raw;
                    boolean empty = "lista".equals(type) && result.getJSONArray("regras").length()==0;
                    if (samples >= (empty ? 12 : 3)) {
                        if (Session.retryRead(empty,reviewRule!=null,sent,false,readRetries)
                                && readAgain(token)) return;
                        if ("ambiguo".equals(type)) fail("Identificação ambígua. Tente atualizar.");
                        else {
                            JSONArray rows = result.getJSONArray("regras");
                            if (reviewRule == null) {
                                show(rows);
                                if (verifyAfterNavigation) {
                                    verifyAfterNavigation = false;
                                    Toast.makeText(this,"Lista atualizada. Confira o estado da regra.",Toast.LENGTH_LONG).show();
                                }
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

    private boolean onRuleToggle(JSONObject rule, boolean desired) {
        if (!active || exiting || manualPanel || reviewRule != null || web == null || !wifi()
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
            return;
        }
        if (sent) {
            reviewRule = null;
            show(rows);
            Toast.makeText(this,"ligado".equals(after) ? "Bloqueio ativado" : "Bloqueio desativado",Toast.LENGTH_SHORT).show();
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
        refresh(); // Só consulta: a operação anterior nunca é reenviada.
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
            COOKIE_LEASE.confirm(pinnedNetwork.getNetworkHandle(),currentWifiId(),SystemClock.elapsedRealtime());
        }
        confirmSavedLogin();
        renderScreen();
    }

    private void renderRows(JSONArray rows) throws JSONException {
        cards.setRows(rows);
        scroll.scrollTo(0,0);
        int count = rows.length();
        status.setText(count == 0 ? "Nenhuma regra cadastrada" :
            count + (count == 1 ? " regra do roteador" : " regras do roteador"));
    }
}
