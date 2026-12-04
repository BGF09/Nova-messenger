package com.nn.messenger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** First standalone NN client prototype. Account and chats are local demo data until a backend exists. */
public final class MainActivity extends Activity {
    private static final int BG=0xFFF4F6FC, INK=0xFF171B2D, MUTED=0xFF788096, PURPLE=0xFF7157E8, BLUE=0xFF4D83F4;
    private SharedPreferences prefs;
    private LinearLayout root;
    private String displayName;
    @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("nn_local",MODE_PRIVATE);displayName=prefs.getString("name","");getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(Color.WHITE);getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);if(displayName.isEmpty())showWelcome();else showHome();}
    private void base(String title,String subtitle){root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(BG);root.setPadding(dp(22),dp(26),dp(22),dp(20));setContentView(root);TextView t=txt(title,INK,27,true);root.addView(t);TextView s=txt(subtitle,MUTED,14,false);s.setPadding(0,dp(7),0,dp(20));root.addView(s);}
    private void showWelcome(){base("Твой новый круг общения","Добро пожаловать в NN — общение в своём стиле.");TextView logo=txt("NN",Color.WHITE,36,true);logo.setGravity(Gravity.CENTER);logo.setBackground(shape(PURPLE,dp(27)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(88),dp(88));lp.gravity=Gravity.CENTER_HORIZONTAL;lp.bottomMargin=dp(26);root.addView(logo,lp);TextView headline=txt("Всё начинается с тебя",INK,22,true);headline.setGravity(Gravity.CENTER);root.addView(headline);TextView desc=txt("Создай профиль, выбери аватар и настрой плавность интерфейса. Сейчас это локальный прототип — сервер подключим следующим этапом.",MUTED,14,false);desc.setGravity(Gravity.CENTER);desc.setPadding(0,dp(12),0,dp(26));root.addView(desc);button(root,"Создать аккаунт",this::showRegistration);button(root,"Настройки оформления",this::showSettings);}
    private void showRegistration(){base("Создать профиль","Это пока локальная регистрация на этом устройстве.");EditText name=field("Как тебя называть",InputType.TYPE_CLASS_TEXT);EditText nick=field("Придумай @username",InputType.TYPE_CLASS_TEXT);root.addView(name);space(root,10);root.addView(nick);space(root,16);TextView av=txt("Выбери аватар",INK,15,true);root.addView(av);LinearLayout avatars=new LinearLayout(this);avatars.setGravity(Gravity.CENTER);String[] emojis={"🌙","🦊","🐸","⭐","🪐"};for(String e:emojis){TextView v=txt(e,INK,26,true);v.setGravity(Gravity.CENTER);v.setBackground(shape(Color.WHITE,dp(18)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(58),1);p.setMargins(dp(3),dp(10),dp(3),dp(16));avatars.addView(v,p);v.setOnClickListener(w->{prefs.edit().putString("avatar",e).apply();});}root.addView(avatars);button(root,"Продолжить",()->{String n=name.getText().toString().trim();String u=nick.getText().toString().trim().replace("@","");if(n.isEmpty()){name.setError("Введи имя");return;}if(u.isEmpty()){nick.setError("Придумай username");return;}displayName=n;prefs.edit().putString("name",n).putString("username",u).apply();showHome();});button(root,"Назад",this::showWelcome);}
    private void showHome(){base("Привет, "+displayName+" 👋","Твои сообщения и люди рядом — в одном месте.");LinearLayout profile=card();TextView av=txt(prefs.getString("avatar","🌙"),INK,34,true);av.setGravity(Gravity.CENTER);profile.addView(av,new LinearLayout.LayoutParams(dp(66),dp(66)));TextView nm=txt(displayName,INK,19,true);nm.setPadding(0,dp(8),0,dp(2));profile.addView(nm);profile.addView(txt("@"+prefs.getString("username","nn_user"),MUTED,13,false));root.addView(profile);space(root,16);button(root,"✉   Сообщения",()->new AlertDialog.Builder(this).setTitle("Чаты NN").setMessage("Здесь появятся твои диалоги после подключения сервера. Пока это демонстрационный экран.").setPositiveButton("Понятно",null).show());button(root,"🎁   Подарки · Stars и Grams",()->new AlertDialog.Builder(this).setTitle("NN Gifts").setMessage("NN Stars: 0\nNN Grams: 0\n\nБаланс пока демонстрационный. Покупки не выполняются.").setPositiveButton("Ок",null).show());button(root,"⚙   Настройки",this::showSettings);button(root,"Мой профиль",this::showProfile);}
    private void showProfile(){base("Мой профиль","Твоя публичная карточка NN.");TextView av=txt(prefs.getString("avatar","🌙"),INK,48,true);av.setGravity(Gravity.CENTER);av.setBackground(shape(Color.WHITE,dp(34)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(104),dp(104));p.gravity=Gravity.CENTER_HORIZONTAL;root.addView(av,p);TextView n=txt(displayName,INK,23,true);n.setGravity(Gravity.CENTER);n.setPadding(0,dp(12),0,dp(3));root.addView(n);TextView u=txt("@"+prefs.getString("username","nn_user"),MUTED,14,false);u.setGravity(Gravity.CENTER);root.addView(u);button(root,"Настройки",this::showSettings);button(root,"На главную",this::showHome);}
    private void showSettings(){base("Настройки NN","Подстрой приложение под себя.");addSection("ВНЕШНИЙ ВИД");button(root,"Тема: светлая",()->new AlertDialog.Builder(this).setTitle("Тема").setItems(new String[]{"Светлая","Тёмная","Как в системе"},(d,w)->toast("Тема будет включена в следующем обновлении" )).show());addSection("ПЛАВНОСТЬ ИНТЕРФЕЙСА");String[] modes={"Обычная","Плавная","Очень плавная"};int current=prefs.getInt("motion",1);for(int i=0;i<modes.length;i++){final int mode=i;button(root,(current==i?"●  ":"○  ")+modes[i],()->{prefs.edit().putInt("motion",mode).apply();showSettings();});}addSection("ПРОФИЛЬ И ПРИЛОЖЕНИЕ");button(root,"Изменить профиль",this::showProfile);button(root,"Уведомления",()->toast("Уведомления подключим вместе с сервером"));button(root,"Конфиденциальность",()->toast("Настройки приватности появятся до запуска сервера"));button(root,"Выйти из локального профиля",()->new AlertDialog.Builder(this).setMessage("Очистить локальный профиль на этом устройстве?").setNegativeButton("Отмена",null).setPositiveButton("Очистить",(d,w)->{prefs.edit().clear().apply();displayName="";showWelcome();}).show());button(root,"Назад",this::showHome);}
    private void addSection(String s){TextView t=txt(s,PURPLE,11,true);t.setPadding(dp(4),dp(18),0,dp(6));root.addView(t);}
    private EditText field(String hint,int type){EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setInputType(type);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setPadding(dp(16),0,dp(16),0);e.setBackground(shape(Color.WHITE,dp(16)));return e;}
    private void button(LinearLayout parent,String label,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(INK);b.setTextSize(15);b.setBackground(shape(Color.WHITE,dp(16)));b.setOnClickListener(v->action.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(54));p.bottomMargin=dp(10);parent.addView(b,p);}
    private LinearLayout card(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(18),dp(18),dp(18),dp(18));l.setBackground(shape(Color.WHITE,dp(22)));return l;}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    private TextView txt(String s,int c,int size,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextColor(c);t.setTextSize(size);t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);return t;}
    private void space(LinearLayout l,int h){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private void toast(String s){android.widget.Toast.makeText(this,s,android.widget.Toast.LENGTH_SHORT).show();}
}
