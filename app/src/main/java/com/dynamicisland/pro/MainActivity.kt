package com.dynamicisland.pro

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.os.SystemClock
import android.widget.Button
import android.widget.Chronometer
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var info: TextView
    private val prefs by lazy { getSharedPreferences("island", MODE_PRIVATE) }
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(20),dp(26),dp(20),dp(24))
            setBackgroundColor(Color.rgb(9,11,17))
        }
        val scroll=android.widget.ScrollView(this).apply { isFillViewport=true; addView(root) }
        root.addView(TextView(this).apply {
            text="MEGO"; textSize=13f; letterSpacing=0.24f
            setTextColor(Color.rgb(151,123,255)); gravity=Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text="Dynamic Island"; textSize=29f; typeface=android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); gravity=Gravity.CENTER; setPadding(0,dp(4),0,dp(5))
        })
        root.addView(TextView(this).apply {
            text="خصص مكان الجزيرة وحجمها بالطريقة اللي تناسبك"
            textSize=13f; setTextColor(Color.LTGRAY); gravity=Gravity.CENTER
            setPadding(0,0,0,dp(20))
        })
        info=TextView(this).apply {
            text="● الجزيرة متوقفة"; textSize=13f; setTextColor(Color.rgb(190,190,205))
            setPadding(dp(14),dp(12),dp(14),dp(12))
            background=panel()
        }
        root.addView(info, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(14) })

        section(root,"التشغيل والصلاحيات")
        action(root,"السماح بالظهور فوق التطبيقات") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        action(root,"تفعيل إشعارات التطبيقات وواتساب") {
            startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }
        action(root,"السماح بقراءة حالة المكالمات") {
            if(Build.VERSION.SDK_INT>=23 && checkSelfPermission(Manifest.permission.READ_PHONE_STATE)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE),2)
            else toast("الصلاحية مفعّلة")
        }
        action(root,"تشغيل الجزيرة") {
            if(!Settings.canDrawOverlays(this)) toast("فعّل صلاحية الظهور فوق التطبيقات أولاً")
            else { startService(Intent(this,IslandService::class.java)); info.text="● الجزيرة تعمل الآن"; toast("تم التشغيل") }
        }
        action(root,"إيقاف الجزيرة") {
            stopService(Intent(this,IslandService::class.java)); info.text="● الجزيرة متوقفة"
        }

        section(root,"المكان على الشاشة")
        seek(root,"المكان الأفقي",0,resources.displayMetrics.widthPixels, prefs.getInt("pos_x",-1)) { value ->
            prefs.edit().putInt("pos_x",value).apply(); refresh()
        }
        seek(root,"المكان الرأسي",0,resources.displayMetrics.heightPixels, prefs.getInt("pos_y",dp(8))) { value ->
            prefs.edit().putInt("pos_y",value).apply(); refresh()
        }
        root.addView(TextView(this).apply {
            text="تقدر كمان تسحب الجزيرة بإصبعك لأي مكان على الشاشة."
            textSize=12f; setTextColor(Color.LTGRAY); setPadding(dp(4),dp(3),dp(4),dp(12))
        })

        section(root,"حجم الجزيرة")
        seek(root,"العرض",100,resources.displayMetrics.widthPixels.coerceAtMost(dp(420)),prefs.getInt("custom_width",dp(126))) { value ->
            prefs.edit().putInt("custom_width",value).apply(); refresh()
        }
        seek(root,"الارتفاع",24,dp(110),prefs.getInt("custom_height",dp(36))) { value ->
            prefs.edit().putInt("custom_height",value).apply(); refresh()
        }
        section(root,"لون الجزيرة")
        val colors=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        listOf("أسود" to "#080808","بنفسجي" to "#8B5CF6","أزرق" to "#2563EB","أخضر" to "#16A34A").forEach { (name,color) ->
            colors.addView(Button(this).apply {
                text=name; textSize=11f; setOnClickListener { prefs.edit().putString("color",color).apply(); refresh() }
            },LinearLayout.LayoutParams(0,dp(48),1f).apply { setMargins(dp(2),dp(2),dp(2),dp(2)) })
        }
        root.addView(colors)

        section(root,"المؤقت")
        val clock=Chronometer(this).apply {
            textSize=25f; setTextColor(Color.WHITE); base=SystemClock.elapsedRealtime()
        }
        root.addView(clock)
        action(root,"بدء المؤقت") { clock.base=SystemClock.elapsedRealtime(); clock.start() }
        action(root,"إيقاف المؤقت") { clock.stop() }
        action(root,"إعادة ضبط المؤقت") { clock.stop(); clock.base=SystemClock.elapsedRealtime() }

        action(root,"إعادة ضبط مكان وحجم الجزيرة") {
            prefs.edit().remove("pos_x").putInt("pos_y",dp(8)).putInt("custom_width",dp(126))
                .putInt("custom_height",dp(36)).putFloat("size",1f).apply()
            refresh()
            toast("تمت إعادة الضبط")
        }
        setContentView(scroll)
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),3)
    }

    private fun panel()=android.graphics.drawable.GradientDrawable().apply {
        setColor(Color.rgb(25,28,39)); cornerRadius=dp(16).toFloat()
        setStroke(dp(1),Color.rgb(48,51,66))
    }
    private fun section(root:LinearLayout,title:String) {
        root.addView(TextView(this).apply {
            text=title; textSize=16f; typeface=android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); setPadding(dp(3),dp(20),dp(3),dp(8))
        })
    }
    private fun action(root:LinearLayout,title:String,run:()->Unit) {
        root.addView(Button(this).apply {
            text=title; isAllCaps=false; textSize=13f; setOnClickListener { run() }
        },LinearLayout.LayoutParams(-1,dp(48)).apply { bottomMargin=dp(5) })
    }
    private fun seek(root:LinearLayout,title:String,min:Int,max:Int,current:Int,onChange:(Int)->Unit) {
        val value=TextView(this).apply { setTextColor(Color.LTGRAY); textSize=12f }
        val bar=SeekBar(this).apply {
            this.max=(max-min).coerceAtLeast(1)
            progress=(current.coerceIn(min,max)-min)
        }
        fun show(v:Int) { value.text="$title: $v px" }
        show(bar.progress+min)
        root.addView(value)
        root.addView(bar,LinearLayout.LayoutParams(-1,dp(42)))
        bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar:SeekBar?,progress:Int,fromUser:Boolean) {
                show(progress+min); if(fromUser) onChange(progress+min)
            }
            override fun onStartTrackingTouch(seekBar:SeekBar?) {}
            override fun onStopTrackingTouch(seekBar:SeekBar?) {}
        })
    }
    private fun refresh() { sendBroadcast(Intent(IslandService.ACTION_REFRESH).setPackage(packageName)) }
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
}