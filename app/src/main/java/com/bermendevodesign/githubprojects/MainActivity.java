package com.bermendevodesign.githubprojects;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private int count = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView counterView = findViewById(R.id.counter);
        Button button = findViewById(R.id.tap_button);

        button.setOnClickListener(v -> {
            count++;
            counterView.setText(getString(R.string.tap_count, count));
            Toast.makeText(this, R.string.toast_message, Toast.LENGTH_SHORT).show();
        });
    }
}
