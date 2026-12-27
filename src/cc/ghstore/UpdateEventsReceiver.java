package cc.ghstore;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机调度周期检查；应用安装、替换、卸载后触发一次检查。 */
public class UpdateEventsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        // 检测项目更新只允许手动触发；消息轮询需要在开机/安装后恢复。
        MessageScheduler.schedule(context);
    }
}
