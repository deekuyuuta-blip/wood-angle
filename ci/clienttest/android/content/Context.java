package android.content;
/** 試験用の代役（PlcClient が使う分だけ） */
public class Context {
    public static final String CONNECTIVITY_SERVICE = "connectivity";
    public Context getApplicationContext() { return this; }
    public Object getSystemService(String name) { return null; }
}
