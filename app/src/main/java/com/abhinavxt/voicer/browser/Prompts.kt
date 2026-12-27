package com.abhinavxt.voicer.browser

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import com.abhinavxt.voicer.R
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse

/** Dialogs that pages ask for: alerts, questions, drop-down lists and sign-ins. */
class Prompts(private val activity: Activity) : PromptDelegate {
    private val open = mutableSetOf<AlertDialog>()

    var dark = false
    private val themed
        get() = ContextThemeWrapper(activity, if (dark) R.style.Theme_Voicer_Dark else R.style.Theme_Voicer_Light)

    /** While the app is locked. The questions wait: pages have to be answered. */
    var hidden = false
        set(value) {
            if (field == value) return
            field = value
            // A copy: showing or hiding must not trip over one that closes.
            for (dialog in open.toList()) if (value) dialog.hide() else dialog.show()
        }

    override fun onAlertPrompt(session: GeckoSession, prompt: PromptDelegate.AlertPrompt) =
        show(prompt, prompt.title, prompt.message) { setPositiveButton("OK") { _, _ -> it(prompt.dismiss()) } }

    override fun onButtonPrompt(session: GeckoSession, prompt: PromptDelegate.ButtonPrompt) =
        show(prompt, prompt.title, prompt.message) {
            setPositiveButton("OK") { _, _ -> it(prompt.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE)) }
            setNegativeButton("Cancel") { _, _ -> it(prompt.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE)) }
        }

    override fun onTextPrompt(session: GeckoSession, prompt: PromptDelegate.TextPrompt) =
        show(prompt, prompt.title, prompt.message) {
            val field = field(prompt.defaultValue)
            setView(column(field))
            setPositiveButton("OK") { _, _ -> it(prompt.confirm(field.text.toString())) }
            setNegativeButton("Cancel") { _, _ -> it(prompt.dismiss()) }
        }

    override fun onAuthPrompt(session: GeckoSession, prompt: PromptDelegate.AuthPrompt) =
        show(prompt, prompt.title, prompt.message) {
            val onlyPassword =
                prompt.authOptions.flags and PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD != 0
            val user = field(prompt.authOptions.username).apply { hint = "Username" }
            val password = field(null).apply {
                hint = "Password"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            setView(if (onlyPassword) column(password) else column(user, password))
            setPositiveButton("Sign in") { _, _ ->
                val secret = password.text.toString()
                it(if (onlyPassword) prompt.confirm(secret) else prompt.confirm(user.text.toString(), secret))
            }
            setNegativeButton("Cancel") { _, _ -> it(prompt.dismiss()) }
        }

    override fun onChoicePrompt(session: GeckoSession, prompt: PromptDelegate.ChoicePrompt) =
        show(prompt, prompt.title, prompt.message.takeIf { prompt.choices.isEmpty() }) {
            val choices = prompt.choices.flatMap { c -> c.items?.toList() ?: listOf(c) }.filter { !it.separator }
            val labels = choices.map { it.label }.toTypedArray()
            if (prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE) {
                val checked = BooleanArray(choices.size) { i -> choices[i].selected }
                setMultiChoiceItems(labels, checked) { _, i, on -> checked[i] = on }
                setPositiveButton("OK") { _, _ ->
                    it(prompt.confirm(choices.filterIndexed { i, _ -> checked[i] }.map { c -> c.id }.toTypedArray()))
                }
            } else {
                setSingleChoiceItems(labels, choices.indexOfFirst { c -> c.selected }) { dialog, i ->
                    if (!choices[i].disabled) {
                        it(prompt.confirm(choices[i]))
                        dialog.dismiss()
                    }
                }
            }
        }

    override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: PromptDelegate.BeforeUnloadPrompt) =
        show(prompt, "Leave this page?", "What you entered may be lost.") {
            setPositiveButton("Leave") { _, _ -> it(prompt.confirm(AllowOrDeny.ALLOW)) }
            setNegativeButton("Stay") { _, _ -> it(prompt.confirm(AllowOrDeny.DENY)) }
        }

    override fun onRepostConfirmPrompt(session: GeckoSession, prompt: PromptDelegate.RepostConfirmPrompt) =
        show(prompt, "Send the form again?", "Reloading this page repeats what you sent.") {
            setPositiveButton("Send") { _, _ -> it(prompt.confirm(AllowOrDeny.ALLOW)) }
            setNegativeButton("Cancel") { _, _ -> it(prompt.confirm(AllowOrDeny.DENY)) }
        }

    /** Shows a dialog; closing it any other way than by its buttons dismisses the prompt. */
    private fun show(
        prompt: PromptDelegate.BasePrompt,
        title: String?,
        message: String?,
        build: AlertDialog.Builder.(answer: (PromptResponse) -> Unit) -> Unit,
    ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        var answered = false
        val answer = { response: PromptResponse ->
            if (!answered) {
                answered = true
                result.complete(response)
            }
        }
        lateinit var dialog: AlertDialog
        val closed = {
            if (open.remove(dialog) && !prompt.isComplete) answer(prompt.dismiss())
        }
        dialog = AlertDialog.Builder(themed)
            .setTitle(title?.ifBlank { null })
            .setMessage(message?.ifBlank { null })
            .apply { build(answer) }
            .setOnDismissListener { closed() }
            .create()
        // The page may withdraw its question, for example by navigating away.
        prompt.delegate = object : PromptDelegate.PromptInstanceDelegate {
            override fun onPromptDismiss(prompt: PromptDelegate.BasePrompt) {
                dialog.dismiss()
                // One that was never shown does not say that it has closed.
                closed()
            }
        }
        open += dialog
        if (!hidden) dialog.show()
        return result
    }

    private fun field(text: String?) = EditText(themed).apply {
        setText(text.orEmpty())
        setSingleLine()
        imeOptions = imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    }

    private fun column(vararg fields: EditText) = LinearLayout(themed).apply {
        orientation = LinearLayout.VERTICAL
        val pad = (20 * resources.displayMetrics.density).toInt()
        setPadding(pad, 0, pad, 0)
        fields.forEach(::addView)
    }
}
