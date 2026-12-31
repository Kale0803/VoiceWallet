# Room и Compose приносят свои consumer-правила; своих пока нет.

# Tink (внутри androidx.security-crypto) ссылается на аннотации, которых нет в рантайме.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
