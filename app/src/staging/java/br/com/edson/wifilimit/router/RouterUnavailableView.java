package br.com.edson.wifilimit.router;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import br.com.edson.wifilimit.R;

/** Native, honest unavailable state. No browser or vendor content. */
public final class RouterUnavailableView extends ScrollView {
    public RouterUnavailableView(Context context, boolean dark, Runnable openFamily) {
        super(context);
        int bg=dark?0xff030406:0xfff8f9fc, ink=dark?0xffe6ecf4:0xff182b43;
        int muted=dark?0xffa5b2c2:0xff596a7e, accent=dark?0xff83bcd9:0xff286cb6;
        setFillViewport(true);
        setBackgroundColor(bg);
        setVerticalScrollBarEnabled(false);
        LinearLayout body=new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(12),dp(32),dp(12),dp(16));
        addView(body,new LayoutParams(-1,-2));
        ImageView icon=new ImageView(context);
        icon.setImageResource(R.drawable.v1_icon_router);
        icon.setColorFilter(accent);
        icon.setPadding(dp(12),dp(12),dp(12),dp(12));
        icon.setBackground(shape(dark?0xff1a2e3d:0xffdceaf8,18));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        body.addView(icon,new LinearLayout.LayoutParams(dp(58),dp(58)));
        TextView title=text("Roteador ainda não compatível",22,ink,true);
        LinearLayout.LayoutParams titleP=new LinearLayout.LayoutParams(-1,-2);
        titleP.topMargin=dp(16);
        body.addView(title,titleP);
        TextView detail=text("Você pode controlar o Wi-Fi dos aparelhos Android vinculados pela Família.",14,muted,false);
        LinearLayout.LayoutParams detailP=new LinearLayout.LayoutParams(-1,-2);
        detailP.topMargin=dp(8);detailP.bottomMargin=dp(20);
        body.addView(detail,detailP);
        Button action=new Button(context);
        action.setAllCaps(false);
        action.setText("Abrir Família");
        action.setTextSize(16);
        action.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        action.setTextColor(dark?0xff04111f:0xffffffff);
        action.setBackgroundTintList(null);
        action.setBackground(shape(accent,16));
        action.setMinimumHeight(dp(52));
        action.setOnClickListener(v->openFamily.run());
        body.addView(action,new LinearLayout.LayoutParams(-1,-2));
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private TextView text(String value,int sp,int color,boolean bold){
        TextView v=new TextView(getContext());v.setText(value);v.setTextSize(sp);v.setTextColor(color);
        v.setGravity(Gravity.CENTER);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;
    }
}
