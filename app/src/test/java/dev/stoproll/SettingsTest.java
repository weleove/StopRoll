package dev.stoproll;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.ArrayList;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SettingsTest {
    private View byText(Activity activity, String text) {
        ArrayList<View> matches = new ArrayList<>();
        activity.getWindow().getDecorView().findViewsWithText(matches, text, View.FIND_VIEWS_WITH_TEXT);
        assertFalse(matches.isEmpty());
        return matches.get(0);
    }

    @Test public void openingSettingsRequiresAnExplicitTapAfterDisclosure() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        byText(activity, "前往无障碍设置").performClick();
        assertNull(shadowOf(activity).getNextStartedActivity());
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(dialog.isShowing());
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS,
                shadowOf(activity).getNextStartedActivity().getAction());
    }

    @Test public void pauseAndResumePersist() {
        VideoGuardService service = Robolectric.setupService(VideoGuardService.class);
        service.onServiceConnected();
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        byText(activity, "暂停防滑").performClick();
        assertFalse(new Preferences(activity).enabled());
        byText(activity, "恢复防滑").performClick();
        assertTrue(new Preferences(activity).enabled());
        service.onDestroy();
    }

    @Test public void packageSearchAndReset() {
        ExclusionsActivity activity = Robolectric.buildActivity(ExclusionsActivity.class).setup().get();
        EditText search = activity.findViewById(android.R.id.input);
        search.setText("org.example.reader");
        Button add = (Button) byText(activity, "将此包名加入排除名单");
        assertEquals(View.VISIBLE, add.getVisibility());
        add.performClick();
        Preferences prefs = new Preferences(activity);
        assertTrue(prefs.excluded().contains("org.example.reader"));
        byText(activity, "恢复默认").performClick();
        ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Scope.DEFAULT_EXCLUSIONS, prefs.excluded());
    }
}
