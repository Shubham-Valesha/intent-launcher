package com.intentlauncher.app.execution

import com.intentlauncher.app.intent.MessageDraft
import com.intentlauncher.app.intent.Messenger

/**
 * Runtime Android API level, injected so planners and intent builders stay
 * pure Kotlin and can be tested against API 29/30/31/33/34/36 without a device.
 */
data class PlatformCapabilities(val apiLevel: Int = 36) {
    companion object {
        const val REMINDER_MIN_API = 30
    }
}

/** Typed, user-confirmed request for an everyday Android hand-off. */
sealed interface PlatformRequest {
    data class SetTimer(
        val durationSeconds: Int,
        val message: String? = null,
    ) : PlatformRequest

    data class SetAlarm(
        val hour: Int,
        val minute: Int,
        val message: String? = null,
    ) : PlatformRequest

    data class OpenNavigation(
        val destination: String,
        val preferGoogleMaps: Boolean = false,
    ) : PlatformRequest

    data class ComposeMessage(val draft: MessageDraft) : PlatformRequest

    data class CreateNote(
        val title: String? = null,
        val body: String? = null,
    ) : PlatformRequest

    data class CreateReminder(
        val title: String? = null,
        val text: String? = null,
        val timeMillis: Long? = null,
    ) : PlatformRequest
}

/**
 * Android-free description of an Intent. Kept as data so JVM tests can verify
 * the action, extras, URI and API guard without Robolectric.
 */
data class IntentSpec(
    val action: String,
    val dataUri: String? = null,
    val mimeType: String? = null,
    val extras: Map<String, Any> = emptyMap(),
    val targetPackage: String? = null,
)

sealed interface PlatformIntentResult {
    data class Built(val spec: IntentSpec) : PlatformIntentResult
    data class Unsupported(val message: String) : PlatformIntentResult
}

/** Testable Android Intent contract for the 3.2 everyday hand-offs. */
object PlatformIntentBuilder {

    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SET_TIMER = "android.intent.action.SET_TIMER"
    const val ACTION_SET_ALARM = "android.intent.action.SET_ALARM"
    const val ACTION_CREATE_REMINDER = "android.intent.action.CREATE_REMINDER"

    const val ALARM_EXTRA_LENGTH = "android.intent.extra.alarm.LENGTH"
    const val ALARM_EXTRA_MESSAGE = "android.intent.extra.alarm.MESSAGE"
    const val ALARM_EXTRA_HOUR = "android.intent.extra.alarm.HOUR"
    const val ALARM_EXTRA_MINUTES = "android.intent.extra.alarm.MINUTES"
    const val ALARM_EXTRA_SKIP_UI = "android.intent.extra.alarm.SKIP_UI"

    const val EXTRA_TITLE = "android.intent.extra.TITLE"
    const val EXTRA_TEXT = "android.intent.extra.TEXT"
    const val EXTRA_SUBJECT = "android.intent.extra.SUBJECT"
    const val EXTRA_TIME = "android.intent.extra.TIME"
    const val MIME_TEXT_PLAIN = "text/plain"

    fun build(
        request: PlatformRequest,
        capabilities: PlatformCapabilities,
    ): PlatformIntentResult = when (request) {
        is PlatformRequest.SetTimer -> PlatformIntentResult.Built(
            IntentSpec(
                action = ACTION_SET_TIMER,
                extras = buildMap {
                    put(ALARM_EXTRA_LENGTH, request.durationSeconds)
                    request.message?.takeIf { it.isNotBlank() }?.let {
                        put(ALARM_EXTRA_MESSAGE, it)
                    }
                },
            ),
        )

        is PlatformRequest.SetAlarm -> PlatformIntentResult.Built(
            IntentSpec(
                action = ACTION_SET_ALARM,
                extras = buildMap {
                    put(ALARM_EXTRA_HOUR, request.hour)
                    put(ALARM_EXTRA_MINUTES, request.minute)
                    request.message?.takeIf { it.isNotBlank() }?.let {
                        put(ALARM_EXTRA_MESSAGE, it)
                    }
                },
            ),
        )

        is PlatformRequest.OpenNavigation -> PlatformIntentResult.Built(
            IntentSpec(
                action = ACTION_VIEW,
                dataUri = if (request.preferGoogleMaps) {
                    ActionUrls.googleNavigation(request.destination)
                } else {
                    ActionUrls.geoMap(request.destination)
                },
            ),
        )

        is PlatformRequest.ComposeMessage -> {
            val draft = request.draft
            val number = draft.recipient.number
            when {
                !draft.valid -> PlatformIntentResult.Unsupported("Choose a valid phone number and message.")
                draft.app == Messenger.SMS -> PlatformIntentResult.Built(
                    IntentSpec("android.intent.action.SENDTO", "smsto:$number",
                        extras = if (draft.body.isEmpty()) emptyMap() else mapOf("sms_body" to draft.body)),
                )
                else -> {
                    val query = if (draft.body.isEmpty()) "" else "?text=${ActionUrls.encode(draft.body)}"
                    PlatformIntentResult.Built(
                        IntentSpec(ACTION_VIEW, "https://wa.me/${number.drop(1)}$query",
                            targetPackage = checkNotNull(draft.app.packageName)),
                    )
                }
            }
        }

        is PlatformRequest.CreateNote -> {
            val title = request.title?.takeIf { it.isNotBlank() }
            val body = request.body?.takeIf { it.isNotBlank() }
            // ACTION_SEND text/plain is the interoperability path verified with
            // Google Keep: EXTRA_SUBJECT becomes the title and EXTRA_TEXT the
            // note body. ACTION_SEND has no API 34 floor, so this works on every
            // supported Android version. The user picks the receiving app from
            // the system chooser; no package is forced.
            PlatformIntentResult.Built(
                IntentSpec(
                    action = ACTION_SEND,
                    mimeType = MIME_TEXT_PLAIN,
                    extras = buildMap {
                        title?.let { put(EXTRA_SUBJECT, it) }
                        (body ?: title)?.let { put(EXTRA_TEXT, it) }
                    },
                ),
            )
        }

        is PlatformRequest.CreateReminder -> {
            if (capabilities.apiLevel < PlatformCapabilities.REMINDER_MIN_API) {
                PlatformIntentResult.Unsupported(
                    "Reminders require Android 11 (API 30) or newer. " +
                        "Your reminder wasn't sent anywhere and is still in the input field.",
                )
            } else {
                PlatformIntentResult.Built(
                    IntentSpec(
                        action = ACTION_CREATE_REMINDER,
                        extras = buildMap {
                            request.title?.takeIf { it.isNotBlank() }?.let {
                                put(EXTRA_TITLE, it)
                            }
                            request.text?.takeIf { it.isNotBlank() }?.let {
                                put(EXTRA_TEXT, it)
                            }
                            request.timeMillis?.let { put(EXTRA_TIME, it) }
                        },
                    ),
                )
            }
        }
    }
}

/** Expected platform hand-off outcomes, kept as values rather than crashes. */
sealed interface HandoffOutcome {
    data object Dispatched : HandoffOutcome
    data class Unsupported(val message: String) : HandoffOutcome
    data class NoHandler(val message: String) : HandoffOutcome
    data class SecurityDenied(val message: String) : HandoffOutcome
    data class Failed(val message: String) : HandoffOutcome
}
