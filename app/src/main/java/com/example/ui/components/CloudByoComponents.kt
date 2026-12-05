package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.OpenRouterModelOption
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily

enum class ByoProviderPreset(
    val label: String,
    val urlMarker: String,
    val llmBaseUrl: String,
    val defaultLlmModel: String,
    val sttBaseUrl: String?,
    val defaultSttModel: String?
) {
    OPENROUTER(
        label = "OpenRouter",
        urlMarker = "openrouter.ai",
        llmBaseUrl = "https://openrouter.ai/api/v1",
        defaultLlmModel = "openai/gpt-4o-mini",
        sttBaseUrl = null,
        defaultSttModel = null
    ),
    OPENAI(
        label = "OpenAI",
        urlMarker = "api.openai.com",
        llmBaseUrl = "https://api.openai.com/v1",
        defaultLlmModel = "gpt-4o-mini",
        sttBaseUrl = "https://api.openai.com/v1",
        defaultSttModel = "whisper-1"
    ),
    GROQ(
        label = "Groq",
        urlMarker = "api.groq.com",
        llmBaseUrl = "https://api.groq.com/openai/v1",
        defaultLlmModel = "llama-3.3-70b-versatile",
        sttBaseUrl = "https://api.groq.com/openai/v1",
        defaultSttModel = "whisper-large-v3-turbo"
    ),
    LOCAL(
        label = "Local",
        urlMarker = "11434",
        llmBaseUrl = "http://127.0.0.1:11434/v1",
        defaultLlmModel = "qwen2.5:3b",
        sttBaseUrl = null,
        defaultSttModel = null
    )
}

fun isOpenRouterBaseUrl(baseUrl: String): Boolean =
    baseUrl.contains("openrouter.ai", ignoreCase = true)

/**
 * Centered, tactile 2-option selector cards for "Use Cloud BYO for:" (Voice STT / LLM).
 * Clearly reads as interactive selectable options rather than plain text chips.
 */
@Composable
fun ByoTargetOptionRow(
    applyVoice: Boolean,
    applyLlm: Boolean,
    onToggleVoice: () -> Unit,
    onToggleLlm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = RecruitTapeTokens.prefs.hapticsEnabled

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Use Cloud BYO for",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ByoTargetOptionCard(
                icon = Icons.Outlined.RecordVoiceOver,
                label = "Voice (STT)",
                selected = applyVoice,
                onClick = {
                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleVoice()
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("byo_sheet_apply_voice")
            )
            ByoTargetOptionCard(
                icon = Icons.Outlined.Psychology,
                label = "LLM",
                selected = applyLlm,
                onClick = {
                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleLlm()
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("byo_sheet_apply_llm")
            )
        }
    }
}

@Composable
private fun ByoTargetOptionCard(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RecruitTapeTokens.colors
    val interaction = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) colors.studioAccentContainer else MaterialTheme.colorScheme.background,
        animationSpec = tween(180),
        label = "byoOptionBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.studioAccent else colors.hairlineStrong,
        animationSpec = tween(180),
        label = "byoOptionBorder"
    )

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier
            .height(50.dp)
            .pressScale(interaction)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.studioAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(7.dp))
            Icon(
                imageVector = if (selected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) colors.studioAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Single-line provider preset bar (4 providers in Onboarding, 3 Cloud providers in Settings → Cloud).
 * Always remains on one balanced horizontal line without wrapping.
 */
@Composable
fun ByoSingleLinePresetRow(
    currentBaseUrl: String,
    onSelectPreset: (ByoProviderPreset) -> Unit,
    modifier: Modifier = Modifier,
    presets: List<ByoProviderPreset> = ByoProviderPreset.entries
) {
    val colors = RecruitTapeTokens.colors
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = RecruitTapeTokens.prefs.hapticsEnabled

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (presets.size <= 3) 8.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { preset ->
            val isActive = currentBaseUrl.contains(preset.urlMarker, ignoreCase = true)
            val interaction = remember { MutableInteractionSource() }
            val container by animateColorAsState(
                targetValue = if (isActive) colors.studioAccentContainer else MaterialTheme.colorScheme.background,
                animationSpec = tween(170),
                label = "presetBg_${preset.name}"
            )
            val border by animateColorAsState(
                targetValue = if (isActive) colors.studioAccent else colors.hairlineStrong,
                animationSpec = tween(170),
                label = "presetBorder_${preset.name}"
            )

            Surface(
                onClick = {
                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectPreset(preset)
                },
                interactionSource = interaction,
                shape = RoundedCornerShape(12.dp),
                color = container,
                border = BorderStroke(if (isActive) 1.5.dp else 1.dp, border),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pressScale(interaction)
                    .testTag("byo_preset_${preset.label.lowercase()}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 6.dp)
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = if (presets.size <= 3) 12.sp else 11.5.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Live OpenRouter model browser triggered via "Get Models".
 * Supports instant filtering by model name/ID or typing "free" to list free OpenRouter models.
 */
@Composable
fun OpenRouterModelBrowserPanel(
    selectedModelId: String,
    models: List<OpenRouterModelOption>,
    isLoading: Boolean,
    errorMessage: String?,
    onFetchModels: () -> Unit,
    onDismissError: () -> Unit,
    onSelectModel: (OpenRouterModelOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RecruitTapeTokens.colors
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = RecruitTapeTokens.prefs.hapticsEnabled
    val smooth = RecruitTapeTokens.prefs.smoothAnimations

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var listExpanded by rememberSaveable { mutableStateOf(false) }

    val filteredModels = remember(models, searchQuery) {
        val raw = searchQuery.trim().lowercase()
        if (raw.isEmpty()) {
            models
        } else {
            val tokens = raw.split(Regex("\\s+")).filter { it.isNotBlank() }
            val requireFree = tokens.any { it == "free" }
            val otherTerms = tokens.filterNot { it == "free" }
            models.filter { m ->
                val matchesFree = !requireFree || m.isFree
                val matchesTerms = otherTerms.all { term ->
                    m.id.lowercase().contains(term) || m.name.lowercase().contains(term)
                }
                matchesFree && matchesTerms
            }
        }
    }
    val freeOnlyActive = remember(searchQuery) {
        searchQuery.trim().lowercase().split(Regex("\\s+")).any { it == "free" }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    listExpanded = true
                    onFetchModels()
                },
                enabled = !isLoading,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.2.dp, colors.studioAccent.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("openrouter_get_models_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.studioAccent
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Fetching OpenRouter models…")
                } else {
                    Icon(
                        imageVector = if (models.isEmpty()) Icons.Outlined.CloudDownload else Icons.Default.Refresh,
                        contentDescription = null,
                        tint = colors.studioAccent,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (models.isEmpty()) "Get Models" else "Refresh Models (${models.size})",
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (models.isNotEmpty()) {
                OutlinedButton(
                    onClick = { listExpanded = !listExpanded },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(
                        text = if (listExpanded) "Hide" else "Browse",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            InlineStatusBanner(
                message = errorMessage,
                isError = true,
                onDismiss = onDismissError
            )
        }

        AnimatedVisibility(
            visible = listExpanded && models.isNotEmpty(),
            enter = expandVertically(tween(if (smooth) 200 else 0)) + fadeIn(tween(if (smooth) 180 else 0)),
            exit = shrinkVertically(tween(if (smooth) 160 else 0)) + fadeOut(tween(if (smooth) 140 else 0))
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, colors.hairlineStrong),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Compact search bar with instant "free" filtering
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Search model or type \"free\"…",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear model search",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall,
                        shape = RoundedCornerShape(11.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("openrouter_model_search_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    searchQuery = if (freeOnlyActive) {
                                        searchQuery.replace(Regex("(?i)\\bfree\\b"), "").trim()
                                    } else {
                                        if (searchQuery.isBlank()) "free" else "free ${searchQuery.trim()}"
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (freeOnlyActive) colors.studioAccentContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (freeOnlyActive) colors.studioAccent.copy(alpha = 0.55f) else colors.hairline
                                ),
                                modifier = Modifier.testTag("openrouter_filter_free_chip")
                            ) {
                                Text(
                                    text = if (freeOnlyActive) "✓ Free only" else "Free models",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (freeOnlyActive) colors.studioAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = "${filteredModels.size} shown",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(thickness = 1.dp, color = colors.hairline)

                    if (filteredModels.isEmpty()) {
                        Text(
                            text = "No OpenRouter models match \"$searchQuery\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredModels.take(80), key = { it.id }) { option ->
                                val isPicked = option.id.equals(selectedModelId.trim(), ignoreCase = true)
                                Surface(
                                    onClick = {
                                        if (hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelectModel(option)
                                        listExpanded = false
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isPicked) colors.studioAccentContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (isPicked) 1.3.dp else 1.dp,
                                        color = if (isPicked) colors.studioAccent else colors.hairline
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = option.name,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Medium
                                                ),
                                                color = if (isPicked) colors.studioAccent else MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = option.id,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = TelemetryMonoFamily,
                                                    fontSize = 10.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (option.isFree) {
                                                EditorialBadge(
                                                    label = "FREE",
                                                    contentColor = MaterialTheme.colorScheme.onBackground,
                                                    containerColor = colors.studioAccentContainer,
                                                    mono = true
                                                )
                                            }
                                            if (option.contextLabel.isNotEmpty()) {
                                                EditorialBadge(
                                                    label = option.contextLabel,
                                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    mono = true
                                                )
                                            }
                                            if (isPicked) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = colors.studioAccent,
                                                    modifier = Modifier.size(18.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Default.Check,
                                                            contentDescription = "Selected",
                                                            tint = colors.onStudioAccent,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Keeps Base URL inputs hidden by default so users don't have to edit preset URLs,
 * while giving power users / custom Ollama hosts one-tap access under "Custom Base URL".
 */
@Composable
fun CollapsibleBaseUrlSection(
    showLlmUrl: Boolean,
    llmBaseUrl: String,
    onLlmBaseUrlChange: (String) -> Unit,
    showSttUrl: Boolean,
    sttBaseUrl: String,
    onSttBaseUrlChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!showLlmUrl && !showSttUrl) return
    val colors = RecruitTapeTokens.colors
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (smooth) spring(dampingRatio = 0.8f, stiffness = 360f) else tween(0),
        label = "baseUrlChevron"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, colors.hairline),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .testTag("byo_toggle_base_url")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Custom Base URL (Optional)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Hide base URL" else "Show base URL",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRot }
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(if (smooth) 190 else 0)) + fadeIn(tween(if (smooth) 170 else 0)),
            exit = shrinkVertically(tween(if (smooth) 150 else 0)) + fadeOut(tween(if (smooth) 130 else 0))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showLlmUrl) {
                    OutlinedTextField(
                        value = llmBaseUrl,
                        onValueChange = onLlmBaseUrlChange,
                        label = { Text("LLM Base URL (Auto-configured)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("byo_base_url_input")
                    )
                }
                if (showSttUrl) {
                    OutlinedTextField(
                        value = sttBaseUrl,
                        onValueChange = onSttBaseUrlChange,
                        label = { Text("Voice STT Base URL (Auto-configured)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
