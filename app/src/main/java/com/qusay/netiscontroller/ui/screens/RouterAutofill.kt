package com.qusay.netiscontroller.ui.screens

import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged

/** Do not let Android choose the field when the window regains focus from a menu. */
private class TapToFocusPassword(context: Context) : AppCompatEditText(context) {
    var onCredentialTap: (() -> Boolean)? = null
    private var manualEntryRequest = 0
    private var pickerGesture = false
    private var showKeyboardOnWindowFocus = false

    init {
        isFocusableInTouchMode = false
        isFocusable = false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            pickerGesture = canPickCredential()
            if (!pickerGesture && isEnabled) isFocusableInTouchMode = true
        }
        if (pickerGesture) {
            when (event.actionMasked) {
                MotionEvent.ACTION_UP -> {
                    pickerGesture = false
                    if (event.x >= 0f && event.x < width && event.y >= 0f && event.y < height) {
                        performClick()
                        if (onCredentialTap?.invoke() != true) focusForTyping()
                    }
                }
                MotionEvent.ACTION_CANCEL -> pickerGesture = false
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        if (action == AccessibilityNodeInfo.ACTION_CLICK && canPickCredential() &&
            onCredentialTap?.invoke() == true) return true
        if (isEnabled && (action == AccessibilityNodeInfo.ACTION_FOCUS || action == AccessibilityNodeInfo.ACTION_CLICK)) {
            isFocusableInTouchMode = true
        }
        return super.performAccessibilityAction(action, arguments)
    }

    private fun canPickCredential(): Boolean = isEnabled && !hasFocus() && length() == 0 && onCredentialTap != null

    fun endManualEntry() {
        showKeyboardOnWindowFocus = false
        if (!hasFocus()) return
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
        clearFocus()
    }

    fun startManualEntryWhenRequested(request: Int) {
        if (request == manualEntryRequest) return
        manualEntryRequest = request
        if (request != 0) focusForTyping()
    }

    private fun focusForTyping() {
        if (!isAttachedToWindow || !isEnabled) return
        isFocusableInTouchMode = true
        if (requestFocus()) {
            showKeyboardOnWindowFocus = true
            showPendingKeyboard()
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) showPendingKeyboard()
    }

    private fun showPendingKeyboard() {
        if (!showKeyboardOnWindowFocus || !hasWindowFocus() || !hasFocus()) return
        showKeyboardOnWindowFocus = false
        post {
            if (isAttachedToWindow && isEnabled && hasFocus()) {
                context.getSystemService(InputMethodManager::class.java)?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        if (!focused) {
            showKeyboardOnWindowFocus = false
            isFocusableInTouchMode = false
            isFocusable = false
        }
    }
}

@Composable
internal fun RouterPasswordField(
    password: String,
    onPasswordChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    visible: Boolean,
    modifier: Modifier = Modifier,
    onFocusChanged: (Boolean) -> Unit = {},
    onCredentialTap: (() -> Boolean)? = null,
    promptActive: Boolean = false,
    manualEntryRequest: Int = 0,
) {
    val change by rememberUpdatedState(onPasswordChange)
    val focusChanged by rememberUpdatedState(onFocusChanged)
    val color = MaterialTheme.colorScheme.onSurface.toArgb()
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    AndroidView(
        modifier = modifier.heightIn(min = 56.dp),
        factory = { context ->
            TapToFocusPassword(context).apply {
                id = View.generateViewId()
                isSaveEnabled = false
                background = null
                setPadding(0, 0, 0, 0)
                setSingleLine(true)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                isFocusableInTouchMode = false
                isFocusable = false
                textDirection = View.TEXT_DIRECTION_LTR
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                setOnFocusChangeListener { _, focused -> focusChanged(focused) }
                doAfterTextChanged { change(it?.toString().orEmpty()) }
            }
        },
        update = { field ->
            field.onCredentialTap = onCredentialTap
            if (promptActive || !enabled) field.endManualEntry()
            field.isEnabled = enabled && !promptActive
            field.hint = label
            field.setTextColor(color)
            field.setHintTextColor(hintColor)
            val masked = field.transformationMethod is PasswordTransformationMethod
            if (masked == visible) {
                val cursor = field.selectionEnd.coerceAtLeast(0)
                field.transformationMethod = if (visible) null else PasswordTransformationMethod.getInstance()
                field.setSelection(cursor.coerceAtMost(field.length()))
            }
            if (field.text?.toString().orEmpty() != password) {
                field.setText(password)
                field.setSelection(field.length())
            }
            if (!promptActive) field.startManualEntryWhenRequested(manualEntryRequest)
        },
    )
}
