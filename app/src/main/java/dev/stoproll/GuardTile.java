package dev.stoproll;

import android.service.quicksettings.TileService;
import android.widget.Toast;

/** A user-initiated fallback for apps that draw video controls on an opaque surface. */
public final class GuardTile extends TileService {
    @Override public void onClick() {
        super.onClick();
        if (isLocked()) return;
        VideoGuardService service = VideoGuardService.current;
        String message;
        if (service == null || !new Preferences(this).enabled()) {
            message = "请先在 StopRoll 开启防滑和无障碍服务";
        } else {
            service.requestManual();
            message = "收起通知栏，锁定当前页面";
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
