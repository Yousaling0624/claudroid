package app.claudroid.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingPermissionFormatTest {

    // ---------------------------------------------------------------- heading

    @Test
    fun headingUsesTrimmedCustomTitle() {
        val permission = PendingPermission(
            requestId = "r1",
            toolName = "Bash",
            inputJson = "",
            title = "  在主机上构建项目  ",
        )
        assertEquals("在主机上构建项目", PendingPermissionFormat.heading(permission))
    }

    @Test
    fun headingFallsBackToToolNameWhenTitleIsBlankOrMissing() {
        assertEquals(
            "主机请求运行 Write",
            PendingPermissionFormat.heading(
                PendingPermission(requestId = "r1", toolName = "Write", inputJson = "", title = "   "),
            ),
        )
        assertEquals(
            "主机请求运行 Edit",
            PendingPermissionFormat.heading(
                PendingPermission(requestId = "r1", toolName = "Edit", inputJson = ""),
            ),
        )
    }

    // ---------------------------------------------------------------- summary

    @Test
    fun summaryPrefersCommandOverEveryOtherKey() {
        val json = """
            {"command":"  ./gradlew assembleDebug  ","file_path":"/tmp/x","description":"构建"}
        """.trimIndent()
        assertEquals("./gradlew assembleDebug", PendingPermissionFormat.summary(json))
    }

    @Test
    fun summaryWalksTheKeyPriorityInOrder() {
        assertEquals(
            "/work/app/Main.kt",
            PendingPermissionFormat.summary("""{"file_path":"/work/app/Main.kt","path":"/other"}"""),
        )
        assertEquals(
            "/work/app",
            PendingPermissionFormat.summary("""{"path":"/work/app","pattern":"*.kt"}"""),
        )
        assertEquals(
            "TODO",
            PendingPermissionFormat.summary("""{"pattern":"TODO","url":"https://example.com"}"""),
        )
        assertEquals(
            "https://example.com/docs",
            PendingPermissionFormat.summary("""{"url":"https://example.com/docs","query":"docs"}"""),
        )
        assertEquals(
            "gradle",
            PendingPermissionFormat.summary("""{"query":"gradle","description":"搜索"}"""),
        )
        assertEquals(
            "部署到主机",
            PendingPermissionFormat.summary("""{"description":"部署到主机"}"""),
        )
    }

    @Test
    fun summaryFallsBackToContentThenNewString() {
        assertEquals(
            "hello world",
            PendingPermissionFormat.summary("""{"content":"hello world","new_string":"other"}"""),
        )
        assertEquals(
            "new text",
            PendingPermissionFormat.summary("""{"new_string":"new text"}"""),
        )
    }

    @Test
    fun summaryDoesNotFallThroughWhenContentIsNotAString() {
        // Dart picks `content` first and only then checks its type, so a numeric
        // content yields the raw JSON rather than the valid new_string.
        val json = """{"content":42,"new_string":"new text"}"""
        assertEquals(json, PendingPermissionFormat.summary(json))
    }

    @Test
    fun summaryIgnoresNonStringValuesForEveryKey() {
        val json = """{"command":["ls"],"file_path":42,"description":true}"""
        assertEquals(json, PendingPermissionFormat.summary(json))
    }

    @Test
    fun summaryCompactsInvalidJsonAndNonObjectJson() {
        assertEquals(
            "not json at all",
            PendingPermissionFormat.summary("  not   json\n at\tall  "),
        )
        assertEquals("[1, 2, 3]", PendingPermissionFormat.summary(" [1,\n 2,\n 3] "))
        assertEquals("", PendingPermissionFormat.summary("   "))
    }

    @Test
    fun summaryCollapsesWhitespaceIncludingIdeographicSpace() {
        val json = """{"command":"echo　a\n\n b\tc"}"""
        assertEquals("echo a b c", PendingPermissionFormat.summary(json))
    }

    @Test
    fun summaryKeepsExactly280CharactersAndEllipsisesTheNextOne() {
        val exactly = "a".repeat(280)
        assertEquals(exactly, PendingPermissionFormat.summary("""{"command":"$exactly"}"""))

        val oneLonger = "b".repeat(281)
        assertEquals(
            "b".repeat(280) + "…",
            PendingPermissionFormat.summary("""{"command":"$oneLonger"}"""),
        )
    }

    @Test
    fun summaryEllipsisAppliesToRawJsonToo() {
        val raw = "x".repeat(300)
        val summary = PendingPermissionFormat.summary(raw)
        assertEquals(281, summary.length)
        assertTrue(summary.endsWith("…"))
    }

    // ------------------------------------------------------------ remainingMs

    @Test
    fun remainingMsIsZeroWithoutADeadline() {
        assertEquals(0L, PendingPermissionFormat.remainingMs(0, 1_000))
        assertEquals(0L, PendingPermissionFormat.remainingMs(-5, 1_000))
    }

    @Test
    fun remainingMsIsTheSignedDifference() {
        assertEquals(2_000L, PendingPermissionFormat.remainingMs(3_000, 1_000))
        assertEquals(-500L, PendingPermissionFormat.remainingMs(500, 1_000))
    }

    // ------------------------------------------------------- AskUserQuestion

    private val realAsk = """
        {
          "questions": [
            {
              "question": "选择要部署的环境？",
              "header": "部署",
              "multiSelect": false,
              "options": [
                {"label": "预发布", "description": "先验证再上线", "preview": "staging"},
                {"label": "生产", "description": "直接对外"}
              ]
            },
            {
              "question": "需要执行哪些检查？",
              "header": "检查",
              "multiSelect": true,
              "options": [
                {"label": "单元测试"},
                {"label": "静态分析"},
                {"label": "真机冒烟"}
              ]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun tryParseReadsARealAskUserQuestionPayload() {
        val parsed = AskUserQuestionInput.tryParse(realAsk)!!
        assertEquals(2, parsed.questions.size)

        val first = parsed.questions[0]
        assertEquals("选择要部署的环境？", first.question)
        assertEquals("部署", first.header)
        assertFalse(first.multiSelect)
        assertEquals(listOf("预发布", "生产"), first.options.map { it.label })
        assertEquals("先验证再上线", first.options[0].description)
        assertEquals("staging", first.options[0].preview)
        assertEquals("", first.options[1].preview)

        val second = parsed.questions[1]
        assertTrue(second.multiSelect)
        assertEquals(3, second.options.size)
    }

    @Test
    fun tryParseTrimsTextAndDefaultsOptionalFields() {
        val json = """
            {"questions":[{"question":"  继续吗？  ","header":" 确认 ","options":[{"label":" 是 "}]}]}
        """.trimIndent()
        val parsed = AskUserQuestionInput.tryParse(json)!!
        val question = parsed.questions.single()
        assertEquals("继续吗？", question.question)
        assertEquals("确认", question.header)
        assertFalse(question.multiSelect)
        assertEquals("是", question.options.single().label)
        assertEquals("", question.options.single().description)
        assertEquals("", question.options.single().preview)
    }

    @Test
    fun tryParseRejectsMalformedDocuments() {
        assertNull(AskUserQuestionInput.tryParse(""))
        assertNull(AskUserQuestionInput.tryParse("   "))
        assertNull(AskUserQuestionInput.tryParse("not json"))
        assertNull(AskUserQuestionInput.tryParse("[]"))
        assertNull(AskUserQuestionInput.tryParse("""{"questions":"nope"}"""))
        assertNull(AskUserQuestionInput.tryParse("""{"questions":[]}"""))
        assertNull(AskUserQuestionInput.tryParse("""{"questions":{}}"""))
    }

    @Test
    fun tryParseDropsQuestionsWithoutAUsableQuestionText() {
        val json = """
            {"questions":[
              {"question":"   ","options":[{"label":"A"}]},
              {"question":42,"options":[{"label":"A"}]},
              {"options":[{"label":"A"}]},
              {"question":"保留","options":[{"label":"A"}]}
            ]}
        """.trimIndent()
        val parsed = AskUserQuestionInput.tryParse(json)!!
        assertEquals(listOf("保留"), parsed.questions.map { it.question })
    }

    @Test
    fun tryParseDropsAQuestionWhoseOptionsAreAllInvalid() {
        // A question with no usable option can never be answered; the whole question
        // is dropped, and a payload with no remaining question parses to null.
        val json = """
            {"questions":[{"question":"选一个","options":[{"label":"  "},{"label":7},{"nope":"A"}]}]}
        """.trimIndent()
        assertNull(AskUserQuestionInput.tryParse(json))
    }

    @Test
    fun tryParseIgnoresNonStringLabelsAndKeepsTheRest() {
        val json = """
            {"questions":[{"question":"选一个","options":[{"label":7},{"label":"可用"}]}]}
        """.trimIndent()
        val parsed = AskUserQuestionInput.tryParse(json)!!
        assertEquals(listOf("可用"), parsed.questions.single().options.map { it.label })
    }

    @Test
    fun tryParseRequiresARealBooleanForMultiSelect() {
        val json = """
            {"questions":[
              {"question":"字符串 true","multiSelect":"true","options":[{"label":"A"}]},
              {"question":"数字 1","multiSelect":1,"options":[{"label":"A"}]},
              {"question":"布尔 true","multiSelect":true,"options":[{"label":"A"}]}
            ]}
        """.trimIndent()
        val parsed = AskUserQuestionInput.tryParse(json)!!
        assertEquals(listOf(false, false, true), parsed.questions.map { it.multiSelect })
    }

    @Test
    fun tryParseCapsQuestionsAndOptionsAtFour() {
        val questions = (1..5).joinToString(",") { q ->
            val options = (1..5).joinToString(",") { o -> """{"label":"Q$q-O$o"}""" }
            """{"question":"问题$q","options":[$options]}"""
        }
        val parsed = AskUserQuestionInput.tryParse("""{"questions":[$questions]}""")!!
        assertEquals(4, parsed.questions.size)
        assertEquals(listOf("问题1", "问题2", "问题3", "问题4"), parsed.questions.map { it.question })
        assertTrue(parsed.questions.all { it.options.size == 4 })
        assertEquals("Q1-O1", parsed.questions[0].options[0].label)
        assertEquals("Q1-O4", parsed.questions[0].options[3].label)
    }

    // ---------------------------------------------------------------- answers

    private fun ask(
        question: String,
        multiSelect: Boolean,
        vararg options: String,
    ) = AskQuestion(
        question = question,
        multiSelect = multiSelect,
        options = options.map { AskQuestionOption(it) },
    )

    @Test
    fun multiSelectAnswersKeepOptionOrderNotTapOrder() {
        val question = ask("检查", multiSelect = true, "单元测试", "静态分析", "真机冒烟")
        val answer = AskAnswer(
            // A LinkedHashSet with the opposite insertion order proves the ordering
            // comes from the option list, not from how the user tapped.
            selected = linkedSetOf("真机冒烟", "单元测试"),
        )
        assertEquals("单元测试, 真机冒烟", askAnswerText(question, answer))
    }

    @Test
    fun singleSelectKeepsAtMostOneOption() {
        val question = ask("环境", multiSelect = false, "预发布", "生产")
        val answer = AskAnswer(selected = setOf("生产", "预发布"))
        assertEquals("预发布", askAnswerText(question, answer))
    }

    @Test
    fun otherTextIsTrimmedAndAppended() {
        val question = ask("环境", multiSelect = true, "预发布")
        val answer = AskAnswer(
            selected = setOf("预发布"),
            otherSelected = true,
            otherText = "  自建机房  ",
        )
        assertEquals("预发布, 自建机房", askAnswerText(question, answer))
    }

    @Test
    fun blankOtherTextDoesNotCreateAnAnswer() {
        val question = ask("环境", multiSelect = false, "预发布")
        assertEquals(
            "",
            askAnswerText(question, AskAnswer(otherSelected = true, otherText = "   ")),
        )
        // The selected option still counts; only the blank "其他" text is dropped.
        assertEquals(
            "预发布",
            askAnswerText(
                question,
                AskAnswer(selected = setOf("预发布"), otherSelected = true, otherText = ""),
            ),
        )
    }

    @Test
    fun otherTextIsIgnoredWhenOtherIsNotSelected() {
        val question = ask("环境", multiSelect = false, "预发布")
        assertEquals(
            "",
            askAnswerText(question, AskAnswer(otherText = "自建机房")),
        )
    }

    @Test
    fun buildAnswersUsesTheExactQuestionTextAsKey() {
        val questions = listOf(
            ask("选择要部署的环境？", multiSelect = false, "预发布", "生产"),
            ask("需要执行哪些检查？", multiSelect = true, "单元测试", "静态分析"),
        )
        val answers = listOf(
            AskAnswer(selected = setOf("生产")),
            AskAnswer(selected = setOf("静态分析", "单元测试")),
        )
        val result = buildAskAnswers(questions, answers)!!
        assertEquals(
            linkedMapOf(
                "选择要部署的环境？" to "生产",
                "需要执行哪些检查？" to "单元测试, 静态分析",
            ),
            result,
        )
    }

    @Test
    fun buildAnswersReturnsNullWhenAnyQuestionIsUnanswered() {
        val questions = listOf(
            ask("第一题", multiSelect = false, "A", "B"),
            ask("第二题", multiSelect = false, "A", "B"),
        )
        assertNull(
            buildAskAnswers(
                questions,
                listOf(AskAnswer(selected = setOf("A")), AskAnswer()),
            ),
        )
    }

    @Test
    fun buildAnswersRejectsEmptyOrMismatchedLists() {
        assertNull(buildAskAnswers(emptyList(), emptyList()))
        val questions = listOf(ask("问题", multiSelect = false, "A"))
        assertNull(buildAskAnswers(questions, emptyList()))
        assertNull(
            buildAskAnswers(questions, listOf(AskAnswer(), AskAnswer())),
        )
    }
}
