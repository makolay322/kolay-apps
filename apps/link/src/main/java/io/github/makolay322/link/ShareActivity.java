package io.github.makolay322.link;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public class ShareActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Intent intent = getIntent();
        MainActivity.showLength(this, "Paylaş", Intent.ACTION_SEND.equals(intent.getAction())
                ? intent.getCharSequenceExtra(Intent.EXTRA_TEXT) : null);
    }
}
