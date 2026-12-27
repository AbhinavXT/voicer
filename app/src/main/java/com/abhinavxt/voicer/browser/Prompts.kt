package com.abhinavxt.voicer.browser

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import android.text.InputType
import android.text.format.DateFormat
import android.view.ContextThemeWrapper
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.MimeTypeMap
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.abhinavxt.voicer.R
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Dialogs that pages ask for: alerts, questions, drop-down lists, sign-ins, dates and files. */
class Prompts(
    private val activity: Activity,
    /** Lets the user pick files of these types, and answers with copies that a page can have. */
    private val pickFiles: (types: Array<String>, many: Boolean, answer: (List<Uri>) -> Unit) -> Unit,
) : PromptDelegate {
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

    override fun onFilePrompt(session: GeckoSession, prompt: PromptDelegate.FilePrompt): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        if (prompt.type == PromptDelegate.FilePrompt.Type.FOLDER) {
            Toast.makeText(activity, "Whole folders cannot be sent", Toast.LENGTH_LONG).show()
            return GeckoResult.fromValue(prompt.dismiss())
        }
        pickFiles(mimeTypes(prompt.mimeTypes), prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE) { files ->
            // The page may have gone meanwhile.
            if (prompt.isComplete) return@pickFiles
            result.complete(if (files.isEmpty()) prompt.dismiss() else prompt.confirm(activity, files.toTypedArray()))
        }
        return result
    }

    /** Pages name types, or endings such as ".pdf". */
    private fun mimeTypes(asked: Array<String>?): Array<String> {
        val types = asked.orEmpty().filter { it.isNotBlank() }.map {
            if (it.startsWith(".")) MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.drop(1).lowercase()) else it
        }
        // One that Android does not know would leave the user unable to pick such a file.
        return if (types.isEmpty() || null in types) arrayOf("*/*") else types.filterNotNull().distinct().toTypedArray()
    }

    override fun onDateTimePrompt(
        session: GeckoSession, prompt: PromptDelegate.DateTimePrompt,
    ): GeckoResult<PromptResponse> = when (prompt.type) {
        PromptDelegate.DateTimePrompt.Type.TIME -> show(prompt) { answer ->
            timeDialog(PageDates.time(prompt.defaultValue)) { answer(prompt.confirm(PageDates.format(it))) }
                .clearable { answer(prompt.confirm("")) }
        }
        PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> show(prompt) { answer ->
            // The time is asked for after the date, for which this dialog has to go without that being an answer.
            var picked = PageDates.date(prompt.defaultValue, prompt.type)
            dateDialog(prompt) { date ->
                picked = date
                val time = timeDialog(PageDates.time(prompt.defaultValue?.substringAfter('T', ""))) {
                    answer(prompt.confirm(picked.toString() + "T" + PageDates.format(it)))
                }
                time.setOnDismissListener {
                    open.remove(time)
                    if (!prompt.isComplete) answer(prompt.dismiss())
                }
                open += time
                time.secure().show()
            }.clearable { answer(prompt.confirm("")) }
        }
        else -> show(prompt) { answer ->
            dateDialog(prompt) { answer(prompt.confirm(PageDates.format(it, prompt.type))) }
                .clearable { answer(prompt.confirm("")) }
        }
    }

    private fun dateDialog(prompt: PromptDelegate.DateTimePrompt, onPick: (LocalDate) -> Unit): AlertDialog {
        val start = PageDates.date(prompt.defaultValue, prompt.type) ?: LocalDate.now()
        return DatePickerDialog(themed, { _, year, month, day -> onPick(LocalDate.of(year, month + 1, day)) },
            start.year, start.monthValue - 1, start.dayOfMonth).apply {
            fun millis(date: LocalDate) = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            PageDates.date(prompt.minValue, prompt.type)?.let { datePicker.minDate = millis(it) }
            PageDates.date(prompt.maxValue, prompt.type)?.let { datePicker.maxDate = millis(it) }
        }
    }

    private fun timeDialog(start: LocalTime?, onPick: (LocalTime) -> Unit): AlertDialog {
        val time = start ?: LocalTime.now()
        return TimePickerDialog(
            themed, { _, hour, minute -> onPick(LocalTime.of(hour, minute)) },
            time.hour, time.minute, DateFormat.is24HourFormat(activity),
        )
    }

    private fun AlertDialog.clearable(clear: () -> Unit) = apply {
        setButton(AlertDialog.BUTTON_NEUTRAL, "Clear") { _, _ -> clear() }
    }

    /** Dialogs are windows of their own, which do not inherit the app's ban on screenshots. */
    private fun AlertDialog.secure() = apply {
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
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
    ): GeckoResult<PromptResponse> = show(prompt) { answer ->
        AlertDialog.Builder(themed)
            .setTitle(title?.ifBlank { null })
            .setMessage(message?.ifBlank { null })
            .apply { build(answer) }
            .create()
    }

    private fun show(
        prompt: PromptDelegate.BasePrompt, make: (answer: (PromptResponse) -> Unit) -> AlertDialog,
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
            // Unless it has given way to a second one, for the time of day.
            if (open.remove(dialog) && !prompt.isComplete && open.none { it is TimePickerDialog }) answer(prompt.dismiss())
        }
        dialog = make(answer).secure()
        dialog.setOnDismissListener { closed() }
        // The page may withdraw its question, for example by navigating away.
        prompt.delegate = object : PromptDelegate.PromptInstanceDelegate {
            override fun onPromptDismiss(prompt: PromptDelegate.BasePrompt) {
                open.filterIsInstance<TimePickerDialog>().forEach { it.dismiss() }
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
