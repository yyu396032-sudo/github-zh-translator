package com.ghzh.translator;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 极简设置/自检页：确认模块已装、测试翻译能否连通、清缓存。 */
public class SettingsActivity extends Activity {

    private TextView status;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        TranslateCache.init(getApplicationContext());

        ScrollView sc = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (getResources().getDisplayMetrics().density * 20);
        root.setPadding(pad, pad, pad, pad);
        sc.addView(root);

        TextView title = new TextView(this);
        title.setText("GitHub 实时翻译");
        title.setTextSize(22);
        title.setGravity(Gravity.START);
        root.addView(title);

        TextView desc = new TextView(this);
        desc.setText("把 GitHub App 里的英文（Issue、PR、评论、README 等）"
                + "实时翻译成简体中文。\n\n"
                + "使用前提：\n"
                + "1. 已安装 LSPosed，并在模块列表里启用本模块\n"
                + "2. 作用域勾选「GitHub」(com.github.android)\n"
                + "3. 手机能联网\n\n"
                + "启用后请强制停止 GitHub App 再重新打开。");
        desc.setTextSize(15);
        desc.setPadding(0, pad / 2, 0, pad / 2);
        root.addView(desc);

        status = new TextView(this);
        status.setTextSize(15);
        status.setText("点击下面按钮测试翻译。");
        root.addView(status);

        Button test = new Button(this);
        test.setText("测试翻译");
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runTest();
            }
        });
        root.addView(test);

        Button clear = new Button(this);
        clear.setText("清除翻译缓存");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                getSharedPreferences("ghzh_cache", MODE_PRIVATE).edit().clear().apply();
                status.setText("缓存已清除。");
            }
        });
        root.addView(clear);

        setContentView(sc);
    }

    private void runTest() {
        final String sample = "This pull request fixes the crash when opening a repository.";
        status.setText("正在请求翻译服务…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String r = Translator.translate(sample);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (r == null) {
                            status.setText("翻译失败：网络不通或翻译服务不可达。\n"
                                    + "请检查手机能否访问外网。");
                        } else {
                            status.setText("原文：\n" + sample + "\n\n译文：\n" + r);
                        }
                    }
                });
            }
        }).start();
    }
}
