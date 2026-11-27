package com.dynamicisland.pro

import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.res.Configuration
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class IslandService : Service() {
    companion object {
        const val ACTION_NOTIFICATION="com.dynamicisland.pro.NOTIFICATION"
        const val ACTION_REFRESH="com.dynamicisland.pro.REFRESH"
    }
    private lateinit var wm:WindowManager
    private var capsule:LinearLayout?=null
    private var params:WindowManager.LayoutParams?=null
    private var expanded=false
    private var battery="🔋"
    private var alertTitle=""
    private var alertBody=""
    private var call=""
    private var music=""
    private var charging=false
    private var downX=0f
    private var downY=0f
    private var startX=0
    private var startY=0
    private var dragging=false
    private val mainHandler=Handler(Looper.getMainLooper())
    private val hideNotification=Runnable { alertTitle=""; alertBody=""; expanded=false; render() }

    private val receiver=object:BroadcastReceiver(){
        override fun onReceive(context:Context?,intent:Intent?){
            when(intent?.action){
                Intent.ACTION_BATTERY_CHANGED->{
                    val level=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,0)
                    val scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,100).coerceAtLeast(1)
                    val percent=(level*100/scale).coerceIn(0,100)
                    val state=intent.getIntExtra(BatteryManager.EXTRA_STATUS,-1)
                    charging=state==BatteryManager.BATTERY_STATUS_CHARGING || state==BatteryManager.BATTERY_STATUS_FULL
                    battery=if(charging) "⚡ $percent%" else "🔋 $percent%"
                    render()
                }
                ACTION_NOTIFICATION->{
                    alertTitle=intent.getStringExtra("title").orEmpty()
                    alertBody=intent.getStringExtra("body").orEmpty()
                    if(alertTitle.isNotBlank()){mainHandler.removeCallbacks(hideNotification);expanded=false;render();mainHandler.postDelayed(hideNotification,5000L)}
                }
                TelephonyManager.ACTION_PHONE_STATE_CHANGED->{
                    call=when(intent.getStringExtra(TelephonyManager.EXTRA_STATE)){
                        TelephonyManager.EXTRA_STATE_RINGING->"مكالمة واردة"
                        TelephonyManager.EXTRA_STATE_OFFHOOK->"المكالمة جارية"
                        TelephonyManager.EXTRA_STATE_IDLE->""
                        else->call
                    };render()
                }
                ACTION_REFRESH->applyStyle()
            }
        }
    }

    override fun onCreate(){
        super.onCreate()
        wm=getSystemService(WINDOW_SERVICE) as WindowManager
        val filter=IntentFilter().apply{
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(ACTION_NOTIFICATION)
            addAction(ACTION_REFRESH)
            addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        }
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,filter,Context.RECEIVER_EXPORTED) else registerReceiver(receiver,filter)
        // Migrate old saved offsets: earlier builds placed the capsule below the camera.
        val positionPrefs=getSharedPreferences("island",MODE_PRIVATE)
        if(!positionPrefs.getBoolean("top_cutout_position_v1",false)){
            positionPrefs.edit().putInt("pos_x",-1).putInt("pos_y",0).putBoolean("top_cutout_position_v1",true).apply()
        }
        buildCapsule()
        registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let{receiver.onReceive(this,it)}
    }
    override fun onConfigurationChanged(newConfig:Configuration){
        super.onConfigurationChanged(newConfig)
        capsule?.visibility = if(newConfig.orientation==Configuration.ORIENTATION_LANDSCAPE) View.GONE else View.VISIBLE
        if(newConfig.orientation==Configuration.ORIENTATION_PORTRAIT) applyStyle()
    }
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()
    private fun buildCapsule(){
        capsule=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(13),dp(7),dp(13),dp(7))
            background=GradientDrawable().apply{setColor(Color.BLACK);cornerRadius=dp(40).toFloat()}
            elevation=dp(12).toFloat()
            setOnTouchListener { _,event ->
                val p=params ?: return@setOnTouchListener false
                when(event.action){
                    MotionEvent.ACTION_DOWN->{
                        downX=event.rawX;downY=event.rawY;startX=p.x;startY=p.y;dragging=false;true
                    }
                    MotionEvent.ACTION_MOVE->{
                        val dx=(event.rawX-downX).toInt();val dy=(event.rawY-downY).toInt()
                        if(abs(dx)>dp(4)||abs(dy)>dp(4))dragging=true
                        if(dragging){
                            p.x=(startX+dx).coerceIn(0,(resources.displayMetrics.widthPixels-p.width).coerceAtLeast(0))
                            p.y=(startY+dy).coerceIn(0,(resources.displayMetrics.heightPixels-p.height).coerceAtLeast(0))
                            try{wm.updateViewLayout(capsule,p)}catch(_:Exception){}
                            getSharedPreferences("island",MODE_PRIVATE).edit().putInt("pos_x",p.x).putInt("pos_y",p.y).apply()
                        };true
                    }
                    MotionEvent.ACTION_UP->{
                        if(!dragging){
                            expanded=!expanded
                            if(alertTitle.isNotBlank()||call.isNotBlank()||music.isNotBlank())render()
                        } else {
                            render()
                        };true
                    }
                    else->true
                }
            }
        }
        val prefs=getSharedPreferences("island",MODE_PRIVATE)
        val screenW=resources.displayMetrics.widthPixels
        val w=dp(prefs.getInt("custom_width",126))
        val h=dp(prefs.getInt("custom_height",36))
        val savedX=prefs.getInt("pos_x",-1)
        val savedY=prefs.getInt("pos_y",0)
        params=WindowManager.LayoutParams(
            w,h,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply{
            gravity=Gravity.TOP or Gravity.LEFT
            x=if(savedX<0)(screenW-w)/2 else savedX.coerceIn(0,(screenW-w).coerceAtLeast(0))
            y=savedY.coerceAtLeast(0)
            if(Build.VERSION.SDK_INT>=28) layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(capsule,params)
        // Keep the island from rotating sideways over landscape/full-screen video.
        capsule?.visibility = if(resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE) View.GONE else View.VISIBLE
        applyStyle()
    }
    private fun applyStyle(){
        val prefs=getSharedPreferences("island",MODE_PRIVATE)
        val color=try{Color.parseColor(prefs.getString("color","#080808"))}catch(_:Exception){Color.BLACK}
        capsule?.background=GradientDrawable().apply{setColor(color);cornerRadius=dp(40).toFloat()}
        val p=params
        if(p!=null){
            val w=dp(prefs.getInt("custom_width",126))
            val h=dp(prefs.getInt("custom_height",36))
            p.width=w.coerceIn(dp(90),resources.displayMetrics.widthPixels)
            p.height=h.coerceIn(dp(24),dp(140))
            val x=prefs.getInt("pos_x",-1)
            p.x=if(x<0)(resources.displayMetrics.widthPixels-p.width)/2 else x.coerceIn(0,(resources.displayMetrics.widthPixels-p.width).coerceAtLeast(0))
            p.y=prefs.getInt("pos_y",0).coerceIn(0,(resources.displayMetrics.heightPixels-p.height).coerceAtLeast(0))
            try{wm.updateViewLayout(capsule,p)}catch(_:Exception){}
        }
        render()
    }
    private fun label(value:String,size:Float,bold:Boolean=false):TextView =
        TextView(this).apply{
            text=value;setTextColor(Color.WHITE);textSize=size
            if(bold)typeface=Typeface.DEFAULT_BOLD
            maxLines=1;ellipsize=TextUtils.TruncateAt.END;gravity=Gravity.CENTER_VERTICAL
        }
    private fun resize(width:Int,height:Int){
        val p=params?:return
        p.width=dp(width).coerceAtMost(resources.displayMetrics.widthPixels)
        p.height=dp(height)
        try{wm.updateViewLayout(capsule,p)}catch(_:Exception){}
    }
    private fun render(){
        val box=capsule?:return
        box.removeAllViews()
        val hasNotification=alertTitle.isNotBlank()
        val hasActivity=hasNotification||call.isNotBlank()||music.isNotBlank()
        if(expanded&&hasActivity){
            resize(340,if(alertBody.isNotBlank())82 else 66)
            box.orientation=LinearLayout.VERTICAL;box.gravity=Gravity.CENTER_VERTICAL
            box.setPadding(dp(17),dp(10),dp(17),dp(10))
            val title=when{call.isNotBlank()->call;hasNotification->alertTitle;else->"التحكم بالموسيقى"}
            box.addView(label(title,14f,true))
            val detail=when{alertBody.isNotBlank()->alertBody;music.isNotBlank()->music;else->battery}
            box.addView(label(detail,12f))
            if(music.isNotBlank())box.addView(label("⏮       ▶ / Ⅱ       ⏭",14f,true))
            box.setOnClickListener{expanded=false;render()}
        }else if(hasActivity){
            resize(340,62)
            box.orientation=LinearLayout.HORIZONTAL;box.setPadding(dp(17),dp(8),dp(17),dp(8))
            box.addView(TextView(this).apply{text="●";textSize=15f;setTextColor(Color.WHITE);setPadding(0,0,dp(9),0)})
            val column=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_VERTICAL}
            column.addView(label(if(call.isNotBlank())call else alertTitle,13f,true))
            column.addView(label(if(alertBody.isNotBlank())alertBody else if(music.isNotBlank())music else battery,11f))
            box.addView(column,LinearLayout.LayoutParams(0,dp(42),1f))
            box.setOnClickListener{expanded=true;render()}
        }else{
            val prefs=getSharedPreferences("island",MODE_PRIVATE)
            val w=prefs.getInt("custom_width",126);val h=prefs.getInt("custom_height",36)
            resize(w,h)
            box.orientation=LinearLayout.HORIZONTAL;box.gravity=Gravity.CENTER
            box.setPadding(dp(12),dp(6),dp(12),dp(6))
            // No center dot while idle; show it only during a drag.
            if(dragging) box.addView(label("●",13f,true))
            box.setOnClickListener{expanded=false;render()}
        }
    }
    private fun media(action:String){
        try{
            val manager=getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val sessions=manager.getActiveSessions(ComponentName(this,IslandNotificationListener::class.java))
            val session=sessions.firstOrNull()?:run{music="فعّل صلاحية الإشعارات للموسيقى";render();return}
            when(action){
                "prev"->session.transportControls.skipToPrevious()
                "next"->session.transportControls.skipToNext()
                else->if(session.playbackState?.state==PlaybackState.STATE_PLAYING)session.transportControls.pause() else session.transportControls.play()
            }
            music="♫ "+(session.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?:"الموسيقى")
        }catch(_:Exception){music="فعّل صلاحية الوصول للإشعارات"}
        render()
    }
    override fun onDestroy(){
        mainHandler.removeCallbacks(hideNotification)
        try{unregisterReceiver(receiver)}catch(_:Exception){}
        capsule?.let{try{wm.removeView(it)}catch(_:Exception){}}
        capsule=null;super.onDestroy()
    }
    override fun onBind(intent:Intent?):IBinder?=null
}