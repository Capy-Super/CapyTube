# NewPipeExtractor runs YouTube's player script in Rhino, which finds its classes by name.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
# Only annotations, not present at run time.
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**
# Readable crash reports.
-keepattributes SourceFile,LineNumberTable

# jsoup unpacks its table of HTML characters from long strings, which come out damaged when R8
# optimizes these classes. Every description with a link needs that table.
-keep class org.jsoup.nodes.Entities** { *; }
