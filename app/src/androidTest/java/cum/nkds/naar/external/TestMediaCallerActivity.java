package cum.nkds.naar.external;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;

/** The standalone test APK has no copy of the app's Kotlin runtime. */
public class TestMediaCallerActivity extends Activity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView text = new TextView(this);
        text.setText("External media caller");
        setContentView(text);
        if (savedInstanceState == null) {
            Uri uri = Uri.parse(getIntent().getStringExtra("uri"));
            String viewerPackage = getIntent().getStringExtra("viewerPackage");
            if (viewerPackage == null) throw new IllegalArgumentException("Missing viewerPackage");
            Intent view = new Intent(Intent.ACTION_VIEW);
            view.setClassName(viewerPackage, "cum.nkds.naar.ExternalMediaActivity");
            view.setDataAndType(uri, "image/png");
            view.setClipData(ClipData.newRawUri("photo", uri));
            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(view);
        }
    }
}
