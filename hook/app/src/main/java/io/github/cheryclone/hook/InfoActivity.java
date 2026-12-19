package io.github.cheryclone.hook;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ScrollView;
import android.widget.TextView;

public final class InfoActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setText(
                "奇瑞蓝牙钥匙提取（libxposed API 102）\n\n"
                        + "用法：\n"
                        + "1. 在 LSPosed 中启用本模块，作用域勾选 cn.wfsever.cherycontrol\n"
                        + "2. 强行停止并重新打开奇瑞车控 App\n"
                        + "3. 进入蓝牙钥匙页，点击「连接车辆」（触发一次 connect 即可）\n\n"
                        + "输出文件：\n"
                        + "  /data/user/0/cn.wfsever.cherycontrol/files/chery_key.json\n"
                        + "  /sdcard/Android/data/cn.wfsever.cherycontrol/files/chery_key.json\n\n"
                        + "读取示例（root）：\n"
                        + "  adb shell su -c cat /data/user/0/cn.wfsever.cherycontrol/files/chery_key.json\n\n"
                        + "或（免 root，外部目录）：\n"
                        + "  adb pull /sdcard/Android/data/cn.wfsever.cherycontrol/files/chery_key.json\n\n"
                        + "注意：rootKey + authorizationPayload 等同于车钥匙，仅用于自有车辆，勿上传或分享。");
        tv.setTextSize(15f);
        tv.setPadding(48, 48, 48, 48);
        tv.setTextIsSelectable(true);
        tv.setGravity(Gravity.START);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(tv);
        setContentView(scroll);
    }
}
