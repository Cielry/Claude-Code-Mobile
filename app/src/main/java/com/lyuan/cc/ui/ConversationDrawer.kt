package com.lyuan.cc.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyuan.cc.data.ConversationEntity
import com.lyuan.cc.data.WorkbenchSessionEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationDrawerContent(
    workbench: List<WorkbenchSessionEntity>,
    conversations: List<ConversationEntity>,
    currentConversationId: String,
    currentWorkbenchId: String,
    onNewWorkbench: () -> Unit,
    onSelectWorkbench: (WorkbenchSessionEntity) -> Unit,
    onDeleteWorkbench: (WorkbenchSessionEntity) -> Unit,
    onNewConversation: () -> Unit,
    onSelectConversation: (ConversationEntity) -> Unit,
    onDeleteConversation: (ConversationEntity) -> Unit,
    onClose: () -> Unit,
) {
    ModalDrawerSheet(
        modifier = Modifier.fillMaxHeight(),
        drawerContainerColor = MaterialTheme.colorScheme.background,
        drawerContentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("会话", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onClose) {
                Text("关闭", color = MaterialTheme.colorScheme.onBackground)
            }
        }

        val formatter = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            item(key = "workbench-header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("工作台", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = onNewWorkbench) { Text("新建终端") }
                }
            }
            if (workbench.isEmpty()) {
                item(key = "workbench-empty") {
                    Text(
                        "还没有终端",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(workbench, key = { "w:${it.id}" }) { session ->
                val active = session.id == currentWorkbenchId && currentConversationId.isBlank()
                WorkbenchRow(
                    session = session,
                    active = active,
                    time = formatter.format(Date(session.updatedAt)),
                    onSelect = { onSelectWorkbench(session) },
                    onDelete = { onDeleteWorkbench(session) },
                )
            }

            item(key = "section-divider") {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }

            item(key = "conversation-header") {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("对话", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onNewConversation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { Text("新建对话") }
                    Text(
                        text = "长按对话可删除",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (conversations.isEmpty()) {
                item(key = "conversation-empty") {
                    Text(
                        "还没有对话",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(conversations, key = { "c:${it.id}" }) { conversation ->
                val active = conversation.id == currentConversationId
                ConversationRow(
                    conversation = conversation,
                    active = active,
                    time = formatter.format(Date(conversation.updatedAt)),
                    onSelect = { onSelectConversation(conversation) },
                    onDelete = { onDeleteConversation(conversation) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkbenchRow(
    session: WorkbenchSessionEntity,
    active: Boolean,
    time: String,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (active) Color(0xFFD97757).copy(alpha = 0.18f) else Color.Transparent
            )
            .combinedClickable(onClick = onSelect, onLongClick = onDelete)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = session.title.ifBlank { "终端" },
            fontSize = 15.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) Color(0xFFD97757) else MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = time,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: ConversationEntity,
    active: Boolean,
    time: String,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (active) Color(0xFFD97757).copy(alpha = 0.18f) else Color.Transparent
            )
            .combinedClickable(onClick = onSelect, onLongClick = onDelete)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = conversation.title.ifBlank { "未命名对话" },
            fontSize = 15.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) Color(0xFFD97757)
            else MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = (conversation.workspacePath ?: "默认工作区") + "  ·  " + time,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}