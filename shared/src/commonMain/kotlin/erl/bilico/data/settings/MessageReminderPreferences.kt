package erl.bilico.data.settings

import erl.bilico.data.model.MessageKind
import erl.bilico.data.model.MessageUnreadSummary

/** 消息入口的未读标记样式：隐藏、仅红点、显示具体数字。 */
enum class MessageBadgeMode(val code: Int, val label: String) {
    HIDDEN(0, "隐藏"),
    DOT(1, "红点"),
    NUMBER(2, "数字"),
    ;

    companion object {
        fun fromCode(code: Int): MessageBadgeMode = entries.firstOrNull { it.code == code } ?: NUMBER
    }
}

/** 计入未读数的消息分类，与消息页各标签一一对应。 */
enum class MessageUnreadCategory(val id: String, val label: String, val kind: MessageKind) {
    SESSION("session", "私信", MessageKind.SESSION),
    REPLY("reply", "回复我的", MessageKind.REPLY),
    AT("at", "提及我的", MessageKind.AT),
    LIKE("like", "收到的赞", MessageKind.LIKE),
    SYSTEM("system", "系统消息", MessageKind.SYSTEM),
    ;

    companion object {
        val DEFAULT_TYPES: Set<MessageUnreadCategory> = entries.toSet()
        fun fromId(id: String): MessageUnreadCategory? = entries.firstOrNull { it.id == id }
    }
}

fun MessageUnreadSummary.totalFor(categories: Set<MessageUnreadCategory>): Int =
    categories.sumOf { countOf(it.kind) }

fun messageUnreadTypesSummary(categories: Set<MessageUnreadCategory>): String =
    MessageUnreadCategory.entries
        .filter { it in categories }
        .joinToString("、") { it.label }
        .ifEmpty { "未选择" }
