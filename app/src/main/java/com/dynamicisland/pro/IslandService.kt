package com.dynamicisland.pro

import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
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
import android.telephony.TelephonyManager
import android.text.TextUtils
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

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
                    if(alertTitle.isNotBlank()) { expanded=false; render() }
                }
                TelephonyManager.ACTION_PHONE_STATE_CHANGED->{
                    call=when(intent.getStringExtra(TelephonyManager.EXTRA_STATE)){
                        TelephonyManager.EXTRA_STATE_RINGING->"مكالمة واردة"
                        TelephonyManager.EXTRA_STATE_OFFHOOK->"المكالمة جارية"
                        TelephonyManager.EXTRA_STATE_IDLE->""
                        else->call
                    }; render()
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
        if(Build.VERSION.SDK_INT>=33) registerReceiver(receiver,filter,Context.RECEIVER_EXPORTED) else registerReceiver(receiver,filter)
        buildCapsule()
        registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let{receiver.onReceive(this,it)}
    }

    private fun dp(value:Int)= (value*resources.displayMetrics.density).toInt()

    private fun buildCapsule(){
        capsule=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(13),dp(7),dp(13),dp(7))
            background=GradientDrawable().apply{setColor(Color.BLACK);cornerRadius=dp(40).toFloat()}
            elevation=dp(12).toFloat()
            setOnClickListener{
                expanded=!expanded
                if(alertTitle.isNotBlank() || call.isNotBlank() || music.isNotBlank()) render()
            }
        }
        params=WindowManager.LayoutParams(
            dp(126),dp(36),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply{gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL;y=dp(8)}
        wm.addView(capsule,params)
        applyStyle()
    }

    private fun applyStyle(){
        val prefs=getSharedPreferences("island",MODE_PRIVATE)
        val color=try{Color.parseColor(prefs.getString("color","#080808"))}catch(_:Exception){Color.BLACK}
        capsule?.background=GradientDrawable().apply{setColor(color);cornerRadius=dp(40).toFloat()}
        render()
    }

    private fun label(value:String,size:Float,bold:Boolean=false):TextView =
        TextView(this).apply{
            text=value
            setTextColor(Color.WHITE)
            textSize=size
            if(bold) typeface=Typeface.DEFAULT_BOLD
            maxLines=1
            ellipsize=TextUtils.TruncateAt.END
            gravity=Gravity.CENTER_VERTICAL
        }

    private fun resize(width:Int,height:Int){
        val p=params?:return
        p.width=dp(width); p.height=dp(height)
        try{wm.updateViewLayout(capsule,p)}catch(_:Exception){}
    }

    private fun render(){
        val box=capsule?:return
        box.removeAllViews()
        val hasNotification=alertTitle.isNotBlank()
        val hasActivity=hasNotification || call.isNotBlank() || music.isNotBlank()
        val prefs=getSharedPreferences("island",MODE_PRIVATE)
        val scale=prefs.getFloat("size",1f).coerceIn(0.8f,1.2f)
        box.scaleX=scale; box.scaleY=scale

        if(expanded && hasActivity){
            resize(340,if(alertBody.isNotBlank()) 82 else 66)
            box.orientation=LinearLayout.VERTICAL
            box.gravity=Gravity.CENTER_VERTICAL
            box.setPadding(dp(17),dp(10),dp(17),dp(10))
            val title=when{
                call.isNotBlank()->call
                hasNotification->alertTitle
                else->"التحكم بالموسيقى"
            }
            box.addView(label(title,14f,true))
            val detail=when{
                alertBody.isNotBlank()->alertBody
                music.isNotBlank()->music
                else->battery
            }
            box.addView(label(detail,12f))
            if(music.isNotBlank()){
                box.addView(label("⏮       ▶ / Ⅱ       ⏭",14f,true))
            }
            box.setOnClickListener{expanded=false;render()}
        }else if(hasActivity){
            resize(340,62)
            box.orientation=LinearLayout.HORIZONTAL
            box.setPadding(dp(17),dp(8),dp(17),dp(8))
            val dot=TextView(this).apply{
                text="●";textSize=15f;setTextColor(Color.WHITE);setPadding(0,0,dp(9),0)
            }
            box.addView(dot)
            val column=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_VERTICAL}
            val title=when{
                call.isNotBlank()->call
                else->alertTitle
            }
            column.addView(label(title,13f,true))
            val subtitle=when{
                alertBody.isNotBlank()->alertBody
                music.isNotBlank()->music
                else->battery
            }
            column.addView(label(subtitle,11f))
            box.addView(column,LinearLayout.LayoutParams(0,dp(42),1f))
            box.setOnClickListener{expanded=true;render()}
        }else{
            resize(126,36)
            box.orientation=LinearLayout.HORIZONTAL
            box.gravity=Gravity.CENTER
            box.setPadding(dp(12),dp(6),dp(12),dp(6))
            box.addView(label(if(charging) battery else "●",13f,true))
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
                else->if(session.playbackState?.state==PlaybackState.STATE_PLAYING) session.transportControls.pause() else session.transportControls.play()
            }
            music="♫ "+(session.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?: "الموسيقى")
        }catch(_:Exception){music="فعّل صلاحية الوصول للإشعارات"}
        render()
    }

    override fun onDestroy(){
        try{unregisterReceiver(receiver)}catch(_:Exception){}
        capsule?.let{try{wm.removeView(it)}catch(_:Exception){}}
        capsule=null
        super.onDestroy()
    }
    override fun onBind(intent:Intent?):IBinder?=null
}
