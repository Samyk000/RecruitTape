package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SummaryTemplateEntity
import com.example.ui.theme.RecruitTapeTokens
import kotlinx.coroutines.launch

private data class TemplateStarter(
    val label: String,
    val sections: String
)

private val TEMPLATE_STARTERS = listOf(
    TemplateStarter(
        label = "General Notes",
        sections = """
            ## Overview
            2–3 concise sentences capturing what was discussed.

            ## Key Points
            - Most important takeaways, ideas, and facts mentioned.

            ## Decisions & Next Steps
            - Clear action items, owners, or follow-ups.
        """.trimIndent()
    ),
    TemplateStarter(
        label = "Study / Lecture",
        sections = """
            ## Core Concepts
            - Main topics, definitions, and theories explained.

            ## Examples & Details
            - Supporting examples, formulas, or references shared.

            ## Review Questions
            - Key points worth revisiting later.
        """.trimIndent()
    ),
    TemplateStarter(
        label = "Interview Brief",
        sections = """
            ## Summary
            Brief overview of the conversation and goals.

            ## Key Questions & Answers
            - Format as **Q:** question → **A:** answer.

            ## Open Items
            - Follow-ups or clarifications needed.
        """.trimIndent()
    ),
    TemplateStarter(
        label = "Action Plan",
        sections = """
            ## Decisions Made
            - Concrete choices agreed upon.

            ## Action Items
            - Task, owner, and deadline if mentioned.

            ## Blockers & Risks
            - Any open risks or dependencies raised.
        """.trimIndent()
    )
)

/**
 * Summary Template Manager & General-Purpose Custom Markdown Template Editor.
 *
 * Key stability guarantees:
 * - Tapping outside the drop-up sheet always closes cleanly when browsing/unchanged, or prompts
 *   Save / Discard / Keep Editing when there are unsaved changes (never silently locks the scrim).
 * - System Back dismisses the soft keyboard first, then exits edit mode, then closes the sheet.
 * - Uses bounded height without nested `weight(fill = false)` + `imePadding()` feedback loops so
 *   rapid taps inside the template manager/editor never freeze UI input.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TemplateManagerSheet(
    templates: List<SummaryTemplateEntity>,
    activeTemplateId: String,
    onSelectTemplate: (String) -> Unit,
    onSaveCustomTemplate: (existingId: String?, title: String, description: String, markdownSections: String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingDeleteTemplate by remember { mutableStateOf<SummaryTemplateEntity?>(null) }
    var editingMode by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var initialTitle by remember { mutableStateOf("") }
    var initialDesc by remember { mutableStateOf("") }
    var initialSections by remember { mutableStateOf("") }
    var titleDraft by remember { mutableStateOf("") }
    var descDraft by remember { mutableStateOf("") }
    var sectionsDraft by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var guideExpanded by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }

    val hasUnsavedChanges = editingMode && (
        titleDraft != initialTitle ||
            descDraft != initialDesc ||
            sectionsDraft != initialSections
        )

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isImeVisible = imeBottomPx > 0
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val maxSheetContentHeight = (LocalConfiguration.current.screenHeightDp * 0.78f).dp

    fun hideKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    fun closeSheetSmoothly() {
        if (isClosing) return
        isClosing = true
        hideKeyboard()
        scope.launch {
            runCatching { sheetState.hide() }
            onDismiss()
        }
    }

    fun openEditor(
        id: String?,
        title: String,
        description: String,
        sections: String
    ) {
        if (isClosing) return
        editingId = id
        initialTitle = title
        initialDesc = description
        initialSections = sections
        titleDraft = title
        descDraft = description
        sectionsDraft = sections
        validationError = null
        guideExpanded = false
        showUnsavedDialog = false
        editingMode = true
    }

    fun attemptExitEditorOrClose(closeWholeSheetOnClean: Boolean) {
        if (isClosing) return
        hideKeyboard()
        if (hasUnsavedChanges) {
            showUnsavedDialog = true
            if (closeWholeSheetOnClean) {
                scope.launch { runCatching { sheetState.show() } }
            }
        } else if (closeWholeSheetOnClean) {
            closeSheetSmoothly()
        } else {
            editingMode = false
        }
    }

    fun trySaveCurrentDraft(): Boolean {
        if (titleDraft.trim().isEmpty()) {
            validationError = "Enter a template name before saving."
            return false
        }
        hideKeyboard()
        onSaveCustomTemplate(editingId, titleDraft, descDraft, sectionsDraft)
        editingMode = false
        showUnsavedDialog = false
        return true
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text("Save template changes?") },
            text = {
                Text(
                    text = "You have unsaved changes in this template. Would you like to save or discard them?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!trySaveCurrentDraft()) {
                            showUnsavedDialog = false
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showUnsavedDialog = false }) {
                        Text("Keep Editing")
                    }
                    OutlinedButton(
                        onClick = {
                            showUnsavedDialog = false
                            editingMode = false
                            closeSheetSmoothly()
                        }
                    ) {
                        Text("Discard", color = RecruitTapeTokens.colors.removedInk)
                    }
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = {
            when {
                isClosing -> Unit
                isImeVisible -> {
                    hideKeyboard()
                    scope.launch { runCatching { sheetState.show() } }
                }
                editingMode && hasUnsavedChanges -> {
                    attemptExitEditorOrClose(closeWholeSheetOnClean = true)
                }
                else -> {
                    closeSheetSmoothly()
                }
            }
        },
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.background
    ) {
        // Intercept Back inside the Dialog window so IME closes first, then editor, then sheet.
        BackHandler(enabled = !isClosing) {
            when {
                isImeVisible -> hideKeyboard()
                editingMode -> attemptExitEditorOrClose(closeWholeSheetOnClean = false)
                else -> closeSheetSmoothly()
            }
        }

        if (!editingMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetContentHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Summary Templates",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Choose a layout or create your own structure.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { openEditor(id = null, title = "", description = "", sections = "") },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("create_custom_template_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New", style = MaterialTheme.typography.labelLarge)
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

                pendingDeleteTemplate?.let { target ->
                    ConfirmDestructiveDialog(
                        title = "Delete Template?",
                        message = "Permanently deletes \"${target.title}\". Summaries already generated with it stay saved.",
                        confirmLabel = "Delete",
                        confirmTestTag = "confirm_delete_template_button",
                        onDismiss = { pendingDeleteTemplate = null },
                        onConfirm = {
                            pendingDeleteTemplate = null
                            onDeleteTemplate(target.id)
                        }
                    )
                }

                if (templates.isEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "No templates saved",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Tap + New above to create a custom layout. Summaries still run cleanly in automatic mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                templates.forEach { tpl ->
                    key(tpl.id) {
                        val isSelected = tpl.id == activeTemplateId
                        val headingsPreview = remember(tpl.markdownSections) {
                            tpl.markdownSections.lines()
                                .map { it.trim() }
                                .filter { it.startsWith("## ") }
                                .joinToString(" · ") { it.removePrefix("## ").trim() }
                                .ifBlank { "Open format · adapts naturally" }
                        }

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (isSelected) 1.4.dp else 1.dp,
                                color = if (isSelected) {
                                    RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.7f)
                                } else {
                                    RecruitTapeTokens.colors.hairline
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("template_item_${tpl.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tpl.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected template",
                                            tint = RecruitTapeTokens.colors.studioAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = tpl.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Text(
                                    text = headingsPreview,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = RecruitTapeTokens.colors.hairline.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onSelectTemplate(tpl.id)
                                            closeSheetSmoothly()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (isSelected) {
                                                RecruitTapeTokens.colors.studioAccentContainer
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            },
                                            contentColor = MaterialTheme.colorScheme.onBackground
                                        ),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.3.dp else 1.dp,
                                            color = if (isSelected) {
                                                RecruitTapeTokens.colors.studioAccent
                                            } else {
                                                RecruitTapeTokens.colors.hairlineStrong
                                            }
                                        ),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .testTag("select_template_${tpl.id}")
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = RecruitTapeTokens.colors.studioAccent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = if (isSelected) "Selected" else "Select",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            openEditor(
                                                id = tpl.id,
                                                title = tpl.title,
                                                description = tpl.description,
                                                sections = tpl.markdownSections
                                            )
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairlineStrong),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .testTag("edit_template_${tpl.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Edit",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = { pendingDeleteTemplate = tpl },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            RecruitTapeTokens.colors.removedInk.copy(alpha = 0.35f)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .testTag("delete_template_${tpl.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = RecruitTapeTokens.colors.removedInk,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Delete",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RecruitTapeTokens.colors.removedInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetContentHeight)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { attemptExitEditorOrClose(closeWholeSheetOnClean = false) },
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("cancel_custom_template_button")
                    ) {
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = if (editingId == null) "New Template" else "Edit Template",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Button(
                        onClick = { trySaveCurrentDraft() },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("save_custom_template_button")
                    ) {
                        Text("Save", style = MaterialTheme.typography.labelLarge)
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    validationError?.takeIf { it.isNotBlank() }?.let { errMsg ->
                        InlineStatusBanner(
                            message = errMsg,
                            isError = true,
                            onDismiss = { validationError = null }
                        )
                    }

                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = {
                            titleDraft = it
                            if (validationError != null) validationError = null
                        },
                        label = { Text("Template Name") },
                        placeholder = { Text("e.g. Weekly Sync, Lecture Notes, Client Call") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template_title_input")
                    )

                    OutlinedTextField(
                        value = descDraft,
                        onValueChange = { descDraft = it },
                        label = { Text("Focus or Tone (optional)") },
                        placeholder = { Text("e.g. Short bullet points focused on takeaways") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    TemplateGuideCard(
                        expanded = guideExpanded,
                        onToggle = { guideExpanded = !guideExpanded },
                        onInsertStarter = { starterSections ->
                            sectionsDraft = starterSections
                        }
                    )

                    OutlinedTextField(
                        value = sectionsDraft,
                        onValueChange = { sectionsDraft = it },
                        label = { Text("Sections & Instructions (optional)") },
                        placeholder = { Text("Leave empty for an open, natural summary — or add ## headings…") },
                        supportingText = {
                            Text("Blank templates summarize any topic naturally without forcing fixed sections.")
                        },
                        minLines = 5,
                        maxLines = 11,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template_sections_input")
                    )

                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateGuideCard(
    expanded: Boolean,
    onToggle: () -> Unit,
    onInsertStarter: (String) -> Unit
) {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (smooth) spring(dampingRatio = 0.8f, stiffness = 360f) else tween(0),
        label = "templateGuideChevron"
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("template_guide_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lightbulb,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Template guide & quick starters",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Hide template guide" else "Show template guide",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRot }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(if (smooth) 200 else 0)) + fadeIn(tween(if (smooth) 180 else 0)),
                exit = shrinkVertically(tween(if (smooth) 160 else 0)) + fadeOut(tween(if (smooth) 140 else 0))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                    GuideTipRow("1.", "Leave blank for a clean, topic-neutral summary of any recording.")
                    GuideTipRow("2.", "Use ## Heading lines to lock in the exact sections you want.")
                    GuideTipRow("3.", "Add a 1-line cue under a heading (e.g. \"- 3 bullets max\").")

                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Optional starters (tap to insert)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TEMPLATE_STARTERS.forEach { starter ->
                            SuggestionChip(
                                onClick = { onInsertStarter(starter.sections) },
                                label = {
                                    Text(
                                        text = starter.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideTipRow(number: String, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = number,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
