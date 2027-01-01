package com.dutragusta.photohublogin;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Tela de erro: mostra o stack trace do crash para diagnóstico. */
public class CrashActivity extends Activity {

    static final String EXTRA_TRACE = "trace";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String trace = getIntent() != null
                ? getIntent().getStringExtra(EXTRA_TRACE) : null;
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(32, 32, 32, 32);
        String full = "PhotoHub crashou. Stack trace:\n\n"
                + (trace != null ? trace : "(sem trace)");
        for (String line : full.split("\n")) {
            TextView text = new TextView(this);
            text.setText(line);
            text.setTextColor(Color.rgb(22, 33, 26));
            text.setTextSize(12);
            column.addView(text);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(243, 246, 238));
        scroll.addView(column);
        setContentView(scroll);
    }
}
