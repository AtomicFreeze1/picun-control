# Picun Control R8 rules.
#
# kotlinx.serialization ships its own consumer rules; these keep the generated
# serializers of the bundled model catalogue and preset DTOs explicitly anyway,
# because a stripped serializer would only fail at runtime on a real device.
-keepclassmembers @kotlinx.serialization.Serializable class io.github.picuncontrol.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.picuncontrol.**$$serializer { *; }

# Readable stack traces in user bug reports without shipping full names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
