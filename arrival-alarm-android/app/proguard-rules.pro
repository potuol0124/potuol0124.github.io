# 웹 화면(JS)에서 부르는 함수는 이름이 바뀌면 안 됨
-keepclassmembers class com.potuol.arrivalalarm.MainActivity$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
# 비정상 종료 로그에서 줄 번호를 볼 수 있게
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
