package home.cableprint;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Being opened by Android for a plugged-in machine gives the app permission to use it. */
public class PlugActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!MainActivity.alive) startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
}