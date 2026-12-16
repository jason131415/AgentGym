package com.jason.agentgym.feature.glossary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.InlineActionButton
import com.jason.agentgym.core.ui.components.boldAnnotated
import com.jason.agentgym.core.ui.components.ScreenHeader
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.BeginnerTerm

/**
 * 术语查阅 page (AG-BEG-02): the bundled beginner terms, searchable, fully
 * offline. Reached from the Learn header and every knowledge point reader.
 */
@Composable
fun GlossaryScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GlossaryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val palette = AgentGymThemeTokens.colors

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("glossary_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = Spacing.ContentMaxWidth)
                .fillMaxSize()
                .padding(horizontal = Spacing.Page, vertical = Spacing.MD),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                ScreenHeader("术语", "学习过程中随时查阅", Modifier.weight(1f))
                InlineActionButton("返回", onBack, Modifier.testTag("glossary_back"))
            }
            when (val s = state) {
                GlossaryUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                is GlossaryUiState.Error -> Column(
                    Modifier.fillMaxWidth().padding(top = Spacing.LG),
                    verticalArrangement = Arrangement.spacedBy(Spacing.SM),
                ) {
                    Text("术语表不可用", style = AppTextStyles.cardTitle, color = palette.error)
                    Text(s.message, style = AppTextStyles.supporting, color = palette.textSecondary)
                }

                is GlossaryUiState.Ready -> {
                    OutlinedTextField(
                        value = s.query,
                        onValueChange = viewModel::updateQuery,
                        singleLine = true,
                        placeholder = { Text("搜索术语或英文") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("glossary_search"),
                    )
                    Text(
                        text = "共 ${s.filtered.size} 个术语",
                        style = AppTextStyles.metadata,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(top = Spacing.SM).testTag("glossary_count"),
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.S12),
                        contentPadding = PaddingValues(top = Spacing.SM, bottom = Spacing.LG),
                    ) {
                        items(s.filtered, key = { it.id }) { term ->
                            TermCard(term)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TermCard(term: BeginnerTerm) {
    val palette = AgentGymThemeTokens.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("glossary_term_${term.id}"),
        shape = MaterialTheme.shapes.medium,
        color = palette.card,
        contentColor = palette.textPrimary,
    ) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            Text(
                text = "${term.term}（${term.en}）",
                style = AppTextStyles.cardTitle,
            )
            Text(boldAnnotated(term.definition), style = AppTextStyles.body)
            Text(
                text = "来自：${term.knowledgePointTitle}",
                style = AppTextStyles.caption,
                color = palette.textSecondary,
            )
        }
    }
}
