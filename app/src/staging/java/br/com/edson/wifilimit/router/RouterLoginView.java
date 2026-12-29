package br.com.edson.wifilimit.router;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import br.com.edson.wifilimit.R;

/** Native Pure Neon façade; the credential fields are transient and never saved in a Bundle. */
final class RouterLoginView extends ScrollView {
    final EditText user, password;
    final Button enter, forget;
    final TextView message;
    private final boolean dark;
    private final int ink, muted, accent, panel, bg;
    private Runnable lockCapture=()->{};
    RouterLoginView(Context context, boolean dark) {
        super(context);
        this.dark=dark;
        ink=dark?0xfff8fbff:0xff10233e;
        muted=dark?0xffaab7c8:0xff52647b;
        accent=dark?0xff28caff:0xff0869ee;
        panel=dark?0xff0d131c:0xffedf3f9;
        bg=dark?0xff030406:0xfff8fbff;
        setFillViewport(true);
        setVerticalScrollBarEnabled(false);
        setBackgroundColor(bg);
        setSaveEnabled(false);
        setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);

        LinearLayout frame=new LinearLayout(context);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setGravity(Gravity.CENTER_VERTICAL);
        frame.setPadding(0,dp(12),0,dp(12));
        frame.setFocusableInTouchMode(true);
        addView(frame,new LayoutParams(-1,-2));

        LinearLayout card=new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20),dp(24),dp(20),dp(20));
        card.setBackground(shape(panel,20,0));
        frame.addView(card,new LinearLayout.LayoutParams(-1,-2));

        ImageView illustration=new ImageView(context);
        illustration.setImageResource(R.drawable.ic_pure_router);
        illustration.setColorFilter(accent);
        illustration.setPadding(dp(12),dp(12),dp(12),dp(12));
        illustration.setBackground(shape(dark?0xff102a4a:0xffdceaff,18,0));
        illustration.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams illustrationLayout=new LinearLayout.LayoutParams(dp(58),dp(58));
        illustrationLayout.gravity=Gravity.CENTER_HORIZONTAL;
        illustrationLayout.bottomMargin=dp(16);
        card.addView(illustration,illustrationLayout);
        TextView title=text("Acesso ao roteador",22,ink,true);
        title.setGravity(Gravity.CENTER);
        card.addView(title);
        TextView subtitle=text("Informe seu usuário e senha.",14,muted,false);
        subtitle.setGravity(Gravity.CENTER);
        add(card,subtitle,dp(6),dp(24));
        user=field(context,"Usuário",false);
        password=field(context,"Senha",true);
        add(card,text("Usuário",13,ink,true),0,dp(6));
        add(card,user,0,dp(16));
        add(card,text("Senha",13,ink,true),0,dp(6));
        add(card,password,0,dp(12));
        message=text("",13,muted,false);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        message.setVisibility(View.GONE);
        add(card,message,0,dp(12));
        enter=button(context,"Entrar");
        enter.setTextSize(16);
        enter.setTextColor(dark?0xff04111f:0xffffffff);
        enter.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            dark?new int[]{0xff0875fa,0xff26c3ff}:new int[]{0xff075fdd,0xff0079b5});
        gradient.setCornerRadius(dp(16));
        enter.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),gradient,null));
        enter.setMinimumHeight(dp(52));
        add(card,enter,0,0);
        forget=button(context,"Esquecer login salvo");
        forget.setTextColor(accent);
        forget.setTextSize(13);
        forget.setBackground(new RippleDrawable(ColorStateList.valueOf(0x221687ff),null,shape(0xffffffff,12,0)));
        forget.setVisibility(View.GONE);
        add(frame,forget,dp(8),0);
        user.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        password.setImeOptions(EditorInfo.IME_ACTION_DONE);
        password.setOnEditorActionListener((v,action,event)-> {
            if (action==EditorInfo.IME_ACTION_DONE && enter.isEnabled()) { enter.performClick(); return true; }
            return false;
        });
        frame.requestFocus();
    }

    private int dp(int n) {return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius,int stroke) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        if(stroke!=0) d.setStroke(dp(1),stroke);
        return d;
    }
    private TextView text(String value,int size,int color,boolean bold) {
        TextView v=new TextView(getContext());
        v.setText(value);v.setTextSize(size); v.setTextColor(color);
        if(bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    private void add(LinearLayout parent,View view,int top,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=top;p.bottomMargin=bottom;parent.addView(view,p);
    }
    private Button button(Context context,String title) {
        Button b=new Button(context);
        b.setText(title);b.setAllCaps(false);b.setMinimumHeight(dp(48));
        b.setBackgroundTintList(null);b.setStateListAnimator(null);b.setElevation(0);
        return b;
    }
    private EditText field(Context context,String label,boolean secret) {
        EditText e=new EditText(context);
        e.setSingleLine(true);e.setTextSize(16);e.setTextColor(ink);e.setHintTextColor(muted);
        e.setContentDescription(label);e.setHint(secret?"Digite a senha":"Digite o usuário");
        e.setInputType(InputType.TYPE_CLASS_TEXT | (secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_VARIATION_NORMAL|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        e.setTypeface(Typeface.DEFAULT);
        e.setSaveEnabled(false);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        e.setBackgroundTintList(null);e.setPadding(dp(14),dp(12),dp(14),dp(12));
        e.setMinimumHeight(dp(52));
        e.setBackground(shape(bg,12,dark?0xff34455a:0xffc6d5e5));
        e.setOnFocusChangeListener((v,focused)-> {
            if (focused) lockCapture.run();
            e.setBackground(shape(bg,12,focused?accent:dark?0xff34455a:0xffc6d5e5));
        });
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence text,int start,int count,int after) {
                if (after>0) lockCapture.run();
            }
            public void onTextChanged(CharSequence text,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable text) {}
        });
        return e;
    }
    void setCaptureLock(Runnable lock) {lockCapture=lock;}
    boolean hasPrivateInput() {
        return user.hasFocus() || password.hasFocus() ||
            user.getText().length()!=0 || password.getText().length()!=0;
    }
    void setBusy(boolean busy) {
        enter.setEnabled(!busy); user.setEnabled(!busy); password.setEnabled(!busy);
        forget.setEnabled(!busy);
        enter.setText(busy?"Entrando…":"Entrar");
        enter.setAlpha(busy?0.65f:1f);
    }
    void showMessage(String text,boolean error) {
        message.setText(text);
        message.setTextColor(error?(dark?0xffff7184:0xffb91c3b):muted);
        message.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
    }
    void clear() {
        user.setText(""); password.setText(""); showMessage("",false);setBusy(false);
    }
}
