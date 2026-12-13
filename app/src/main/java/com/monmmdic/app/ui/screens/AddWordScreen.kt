package com.monmmdic.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.monmmdic.app.data.NewWord
import com.monmmdic.app.model.PartOfSpeech
import com.monmmdic.app.ui.AddWordState
import com.monmmdic.app.ui.components.BackToTopThenHome
import com.monmmdic.app.ui.components.SelectorPills
import com.monmmdic.app.ui.components.TextAction

/** Full-height sheet for adding the user's own word. Leaving with text typed asks first. */
@Composable
fun AddWordScreen(
    state: AddWordState,
    onClose: () -> Unit,
    onHome: () -> Unit,
    onSave: (NewWord) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    var monWord by rememberSaveable { mutableStateOf("") }
    var meaning by rememberSaveable { mutableStateOf("") }
    var partOfSpeech by rememberSaveable { mutableStateOf("") }
    var exampleMon by rememberSaveable { mutableStateOf("") }
    var exampleBurmese by rememberSaveable { mutableStateOf("") }

    val word = NewWord(monWord, meaning, partOfSpeech, exampleMon, exampleBurmese)
    var submitted by remember { mutableStateOf<NewWord?>(null) }
    var isConfirmingDiscard by rememberSaveable { mutableStateOf(false) }
    var isLeavingToHome by rememberSaveable { mutableStateOf(false) } // Else to where the form was opened

    val hasText = listOf(monWord, meaning, exampleMon, exampleBurmese).any { it.isNotBlank() }
    val leave = { if (isLeavingToHome) onHome() else onClose() }
    val requestLeave = { toHome: Boolean ->
        if (!state.isSaving) {
            isLeavingToHome = toHome
            if (hasText) isConfirmingDiscard = true else leave()
        }
    }
    val scrollState = rememberScrollState()
    BackToTopThenHome(scrollState, onHome = { requestLeave(true) })

    val firstField = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!hasText) firstField.requestFocus() }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenMargin - 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextAction(text = "Cancel", onClick = { requestLeave(false) }, enabled = !state.isSaving)
            Spacer(modifier = Modifier.weight(1f))
            TextAction(
                text = if (state.isSaving) "Saving" else "Save",
                onClick = {
                    submitted = word
                    onSave(word)
                },
                enabled = !state.isSaving && monWord.isNotBlank() && meaning.isNotBlank()
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(start = ScreenMargin, end = ScreenMargin, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Add word",
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif),
                color = colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )

            // Hidden again as soon as the user changes something.
            if (state.error != null && word == submitted) {
                Text(
                    text = when (state.error) {
                        AddWordState.Error.INCOMPLETE -> "Enter a Mon word and its Burmese meaning."
                        AddWordState.Error.DUPLICATE -> "This word with this meaning is already in the dictionary."
                        AddWordState.Error.SAVE_FAILED -> "The word could not be saved. Please try again."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            WordField(
                label = "MON WORD",
                value = monWord,
                onValueChange = { monWord = it },
                singleLine = true,
                modifier = Modifier.focusRequester(firstField)
            )
            WordField(label = "BURMESE MEANING", value = meaning, onValueChange = { meaning = it })

            Column {
                FieldLabel(text = "PART OF SPEECH", isOptional = true)
                SelectorPills(
                    labels = PartOfSpeech.CHOICES.map(PartOfSpeech::label),
                    selectedIndex = PartOfSpeech.CHOICES.indexOf(partOfSpeech),
                    onSelect = { index ->
                        val choice = PartOfSpeech.CHOICES[index]
                        partOfSpeech = if (choice == partOfSpeech) "" else choice
                    }
                )
            }

            WordField(
                label = "MON EXAMPLE",
                value = exampleMon,
                onValueChange = { exampleMon = it },
                isOptional = true
            )
            WordField(
                label = "BURMESE EXAMPLE",
                value = exampleBurmese,
                onValueChange = { exampleBurmese = it },
                isOptional = true
            )
        }
    }

    if (isConfirmingDiscard) {
        AlertDialog(
            onDismissRequest = { isConfirmingDiscard = false },
            title = { Text(text = "Discard this word?", style = MaterialTheme.typography.titleMedium) },
            confirmButton = {
                TextAction(
                    text = "Discard",
                    onClick = {
                        isConfirmingDiscard = false
                        leave()
                    }
                )
            },
            dismissButton = {
                TextAction(text = "Keep editing", onClick = { isConfirmingDiscard = false })
            },
            containerColor = colorScheme.surface,
            titleContentColor = colorScheme.onSurface,
            tonalElevation = 0.dp
        )
    }
}

@Composable
private fun FieldLabel(text: String, isOptional: Boolean) {
    val colorScheme = MaterialTheme.colorScheme

    Text(
        text = buildAnnotatedString {
            append(text)
            if (isOptional) {
                withStyle(SpanStyle(color = colorScheme.onSurfaceVariant, fontWeight = FontWeight.Normal)) {
                    append("  optional")
                }
            }
        },
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = colorScheme.onBackground
    )
}

@Composable
private fun WordField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isOptional: Boolean = false,
    singleLine: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    var isFocused by remember { mutableStateOf(false) }

    Column {
        FieldLabel(text = label, isOptional = isOptional)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, if (isFocused) colorScheme.primary else Color.Transparent)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colorScheme.onSurface),
                cursorBrush = SolidColor(colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    imeAction = if (singleLine) ImeAction.Next else ImeAction.Default
                ),
                modifier = modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused }
                    .semantics { contentDescription = label.lowercase().replaceFirstChar(Char::uppercase) }
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}
