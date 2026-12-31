package com.example.voicewallet.voice

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent

/** Что служба речи этого телефона сама сообщает о языке. Это заявление службы, а не проверка качества. */
enum class LanguageSupport { LISTED, NOT_LISTED, UNKNOWN }

fun checkLanguageSupport(context: Context, tag: String, onResult: (LanguageSupport) -> Unit) {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            val list = getResultExtras(true).getStringArrayList(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES)
            onResult(languageSupport(list, tag))
        }
    }
    try {
        val details = RecognizerIntent.getVoiceDetailsIntent(context)
            ?: return onResult(LanguageSupport.UNKNOWN)
        context.sendOrderedBroadcast(details, null, receiver, null, Activity.RESULT_OK, null, null)
    } catch (e: RuntimeException) {
        onResult(LanguageSupport.UNKNOWN)
    }
}

internal fun languageSupport(supported: List<String>?, tag: String): LanguageSupport {
    if (supported.isNullOrEmpty()) return LanguageSupport.UNKNOWN
    val language = tag.substringBefore('-')
    val found = supported.any { it.replace('_', '-').substringBefore('-').equals(language, ignoreCase = true) }
    return if (found) LanguageSupport.LISTED else LanguageSupport.NOT_LISTED
}
