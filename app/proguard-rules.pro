# ytnx — R8 rules
# เก็บชื่อคลาสที่อ่านผ่าน reflection น้อยมาก (โปรเจคนี้ parse JSON เองด้วย org.json)
-dontwarn org.slf4j.**
-keep class org.json.** { *; }
# Media3/Compose/Coil มี consumer rules มาด้วยแล้ว

# เก็บข้อมูล stack trace ไว้ debug crash จาก release build
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
