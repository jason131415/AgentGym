package com.jason.agentgym.feature.profile

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jason.agentgym.BuildConfig
import com.jason.agentgym.R
import com.jason.agentgym.core.ui.components.AgentGymTopBar
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.components.SectionHeader
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.BundledCourseFacts

/**
 * AG-UI-02 About page: a product page, not a technical dump.
 *
 * Visual language follows the accepted AG-UI-01 home (soft indigo accent, page
 * gradient, thin hairline containers instead of stacked white cards). Facts are
 * read from [BundledCourseFacts] so the copy can never drift into the retired
 * 369-question statistics, and the version comes from `BuildConfig`.
 *
 * The GitHub / CC links open through the system browser via an external Intent —
 * the app itself declares no INTERNET permission.
 */
@Composable
fun AboutScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AgentGymThemeTokens.colors
    Box(
        modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.homeBgTop, colors.homeBgBottom)))
            .testTag("about_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        val listState = rememberLazyListState()
        // A hairline appears only once the page scrolls, so the fixed bar never
        // looks pasted on an untouched page but also never leaves text flush
        // against the title.
        val scrolled by remember {
            derivedStateOf {
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
            }
        }
        Column(
            Modifier.widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight()
                .padding(horizontal = Spacing.Page),
        ) {
            // Fixed top bar: Back stays reachable however far the reader scrolls.
            Column(Modifier.fillMaxWidth().background(colors.homeBgTop)) {
                AgentGymTopBar("关于", onBack, Modifier.padding(top = Spacing.SM))
                if (scrolled) HorizontalDivider(color = colors.borderSubtle)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().testTag("about_scroll"),
                state = listState,
                contentPadding = PaddingValues(top = Spacing.MD, bottom = Spacing.XL),
                verticalArrangement = Arrangement.spacedBy(Spacing.LG),
            ) {
                item { BrandBlock() }
                item { LearningContentSection() }
                item { PrivacySection() }
                item { CreditsSection() }
                item { FooterNote() }
            }
        }
    }
}

@Composable
private fun BrandBlock() {
    val colors = AgentGymThemeTokens.colors
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.linearGradient(listOf(colors.homeAccentSoft, colors.card)), BrandShape)
            .border(1.dp, colors.borderSubtle, BrandShape)
            .padding(Spacing.Page)
            .testTag("about_brand"),
        verticalArrangement = Arrangement.spacedBy(Spacing.S12),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.S12)) {
            Image(
                // Rasterized legacy icon: painterResource rejects adaptive-icon XML.
                painter = painterResource(R.drawable.ic_launcher_legacy),
                contentDescription = "AgentGym 应用图标",
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(13.dp)),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("AgentGym", style = AppTextStyles.screenTitle, color = colors.textPrimary)
                Text(
                    versionLabel(),
                    style = AppTextStyles.metadata,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("about_version"),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            Text("从零开始，系统学会 AI Agent。", style = AppTextStyles.cardTitle, color = colors.textPrimary)
            Text(
                "将知识阅读、练习与复习，串成一条清晰的学习路径。",
                style = AppTextStyles.bodyCompact,
                color = colors.textSecondary,
            )
        }
    }
}

/** Version always comes from the build; the preview badge follows the build type. */
private fun versionLabel(): String =
    "版本 ${BuildConfig.VERSION_NAME}" + if (BuildConfig.DEBUG) " · 开发预览" else ""

@Composable
private fun LearningContentSection() {
    val colors = AgentGymThemeTokens.colors
    val facts = BundledCourseFacts.Bundled
    Column(
        Modifier.fillMaxWidth().testTag("about_content"),
        verticalArrangement = Arrangement.spacedBy(Spacing.S12),
    ) {
        SectionHeader("学习内容")
        Surface(
            Modifier.fillMaxWidth(),
            shape = PanelShape,
            color = colors.card,
            border = BorderStroke(1.dp, colors.borderSubtle),
        ) {
            Column {
                StatRow(
                    left = StatCell(facts.chapters, "章", "about_stat_chapters"),
                    right = StatCell(facts.sections, "小节", "about_stat_sections"),
                )
                HorizontalDivider(color = colors.borderSubtle)
                StatRow(
                    left = StatCell(facts.knowledgePoints, "知识点", "about_stat_knowledge_points"),
                    right = StatCell(facts.questions, "道练习", "about_stat_questions"),
                )
                HorizontalDivider(color = colors.borderSubtle)
                StatRow(
                    left = StatCell(facts.learningPathStations, "站推荐路径", "about_stat_stations"),
                    right = StatCell(facts.terms, "条术语", "about_stat_terms"),
                )
            }
        }
        Text(
            "基于 Datawhale《Hello-Agents》改编，为初学者重新组织知识讲解、练习和常见误区辨析。",
            style = AppTextStyles.bodyCompact,
            color = colors.textSecondary,
        )
    }
}

private data class StatCell(val value: Int, val unit: String, val tag: String)

@Composable
private fun StatRow(left: StatCell, right: StatCell) {
    Row(Modifier.fillMaxWidth()) {
        StatCellView(left, Modifier.weight(1f))
        StatCellView(right, Modifier.weight(1f))
    }
}

@Composable
private fun StatCellView(cell: StatCell, modifier: Modifier = Modifier) {
    val colors = AgentGymThemeTokens.colors
    Column(
        modifier.padding(horizontal = Spacing.MD, vertical = Spacing.S12),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            "${cell.value}",
            style = AppTextStyles.metric,
            color = colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.testTag(cell.tag),
        )
        Text(cell.unit, style = AppTextStyles.caption, color = colors.textSecondary)
    }
}

@Composable
private fun PrivacySection() {
    val colors = AgentGymThemeTokens.colors
    Column(
        Modifier.fillMaxWidth().testTag("about_privacy"),
        verticalArrangement = Arrangement.spacedBy(Spacing.S12),
    ) {
        SectionHeader("隐私与数据")
        Surface(
            Modifier.fillMaxWidth(),
            shape = PanelShape,
            color = colors.card,
            border = BorderStroke(1.dp, colors.borderSubtle),
        ) {
            Column {
                FactRow(
                    title = "离线学习",
                    body = "课程随应用内置，无需账号，核心学习功能不依赖网络连接。",
                    tag = "about_privacy_offline",
                )
                HorizontalDivider(color = colors.borderSubtle)
                FactRow(
                    title = "数据保存在本机",
                    body = "学习进度、答题记录、复习记录、笔记和高亮保存在当前设备。",
                    tag = "about_data",
                )
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .background(colors.warningContainer, RoundedCornerShape(12.dp))
                .padding(horizontal = Spacing.S12, vertical = Spacing.SM)
                .testTag("about_data_warning"),
            horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                AppIcons.Warning,
                contentDescription = null,
                tint = colors.warning,
                modifier = Modifier.size(18.dp),
            )
            Text(
                "卸载应用或清除应用数据会删除本地学习记录。",
                style = AppTextStyles.bodyCompact,
                color = colors.warning,
            )
        }
    }
}

@Composable
private fun CreditsSection() {
    val colors = AgentGymThemeTokens.colors
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().testTag("about_credits"),
        verticalArrangement = Arrangement.spacedBy(Spacing.S12),
    ) {
        SectionHeader("项目与致谢")
        Surface(
            Modifier.fillMaxWidth(),
            shape = PanelShape,
            color = colors.card,
            border = BorderStroke(1.dp, colors.borderSubtle),
        ) {
            Column {
                FactRow(title = "课程来源", body = "Hello-Agents · Datawhale", tag = "about_source")
                HorizontalDivider(color = colors.borderSubtle)
                FactRow(title = "内容许可", body = "CC BY-NC-SA 4.0", tag = "about_license")
                HorizontalDivider(color = colors.borderSubtle)
                LinkRow("查看原始项目", "about_open_source") { openExternally(context, SOURCE_URL) }
                HorizontalDivider(color = colors.borderSubtle)
                LinkRow("了解内容许可", "about_license_link") { openExternally(context, LICENSE_URL) }
            }
        }
        Text(
            "CC BY-NC-SA 4.0 是课程内容的许可，不适用于 AgentGym 应用源代码。",
            style = AppTextStyles.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun FactRow(title: String, body: String, tag: String) {
    val colors = AgentGymThemeTokens.colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.MD, vertical = Spacing.S12),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = AppTextStyles.cardTitle, color = colors.textPrimary)
        Text(body, style = AppTextStyles.bodyCompact, color = colors.textSecondary, modifier = Modifier.testTag(tag))
    }
}

@Composable
private fun LinkRow(label: String, tag: String, onClick: () -> Unit) {
    val colors = AgentGymThemeTokens.colors
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = Spacing.MD, vertical = Spacing.S12)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = AppTextStyles.bodyCompact,
            color = colors.actionText,
            modifier = Modifier.weight(1f),
        )
        Icon(
            AppIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun FooterNote() {
    Text(
        "用好奇心开始，用练习不断进步。",
        style = AppTextStyles.caption,
        color = AgentGymThemeTokens.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.SM).testTag("about_footer"),
    )
}

private fun openExternally(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private val BrandShape = RoundedCornerShape(22.dp)
private val PanelShape = RoundedCornerShape(18.dp)

private const val SOURCE_URL = "https://github.com/jason131415/hello-agents"
private const val LICENSE_URL = "https://creativecommons.org/licenses/by-nc-sa/4.0/deed.zh-hans"
