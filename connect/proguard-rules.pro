# Igor Connect : règles de R8.

# protobuf-lite (messages de la montre, code généré de connect-garmin) : les champs sont lus par réflexion.
-keep class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
-dontwarn com.google.protobuf.**

# Le contrat avec Igor (kotlinx.serialization) : les sérialiseurs générés et leurs compagnons.
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class work.igor.connect.contrat.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class work.igor.connect.contrat.**$$serializer { *; }
-keepclasseswithmembers class work.igor.connect.contrat.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Les journaux du code repris (slf4j sans liaison : rien n'est écrit) et commons-lang3.
-dontwarn org.slf4j.**
-dontwarn org.apache.commons.lang3.**
