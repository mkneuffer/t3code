package com.mkneuffer.neuffxrcode.data.demo

/** The fictional project demo mode shows. Nothing here names a real product, person or service. */
object DemoScenario {
    const val PROJECT_ID = "demo-project"
    const val PROJECT_TITLE = "garden-planner"

    const val APPROVAL = "demo-approval"
    const val QUESTION = "demo-question"
    const val FAILED = "demo-failed"
    const val DONE = "demo-done"
    const val RUNNING = "demo-running"

    const val APPROVAL_REQUEST = "demo-request-approval"
    const val QUESTION_REQUEST = "demo-request-question"
    const val QUESTION_ID = "date-format"

    const val AGENT_A = "Agent A"
    const val AGENT_B = "Agent B"

    val DATE_FORMATS = listOf(
        "Day Month Year" to "14 March 2027",
        "Month Day Year" to "March 14, 2027",
        "Year-Month-Day" to "2027-03-14",
    )

    const val APPROVAL_PROMPT = "Run the database migration 0007_add_planting_calendar?"
    const val APPROVAL_REASON = "It adds one table for the planting calendar. Existing rows are not changed."
    const val APPROVED_REPLY = "The migration ran. The planting calendar table is in place and all 48 tests pass."
    const val DECLINED_REPLY = "Understood. I left the database as it was and paused the calendar work."

    const val QUESTION_TEXT = "Which date format should the planting calendar use?"
    fun answeredReply(answer: String) = "Thanks. The calendar now shows dates as $answer."

    const val FAILED_TEXT =
        "I could not finish. 2 of 48 tests still fail in the export tests: the column order of the " +
            "exported file changes between runs. I stopped before changing the export format."

    const val DONE_TEXT = "The release bundle is built and all 48 tests pass. I also added a 3D preview of the new raised bed."

    const val REPLY_TEXT = "Got it. I will pick that up now and report back when it is done."

    /** Steps between two pieces of [STREAM]. */
    const val STREAM_PACE = 8L

    val STREAM = listOf(
        "Reading the plant search module. ",
        "It filters the whole plant list on every keystroke, ",
        "which is slow once the list passes a few thousand entries.\n\n",
        "Plan: build a small index keyed by name and by season, ",
        "then answer searches from the index.\n\n",
        "Step 1 of 3: added the index and a test for it. ",
        "Step 2 of 3: search now reads from the index; ",
        "typing feels instant on the sample data. ",
        "Step 3 of 3: removing the old filter and updating the tests.\n\n",
        "All 51 tests pass. Search is about 40 times faster on the sample data.",
    )

    const val MODEL_FILE = "preview/garden-bed.glb"

    data class FileChange(val name: String, val additions: Int, val deletions: Int, val diff: String)

    val DONE_CHANGES = listOf(
        FileChange(
            "build/release.config", 2, 1,
            "@@ -1,4 +1,5 @@\n name = garden-planner\n-version = 1.3.0\n+version = 1.4.0\n+minify = true\n target = release\n",
        ),
        FileChange(
            "src/calendar/season.kt", 6, 2,
            "@@ -10,6 +10,10 @@\n fun seasonFor(month: Int): Season = when (month) {\n-    in 3..5 -> Season.Spring\n-    in 6..8 -> Season.Summer\n+    in 3..5 -> Season.Spring\n+    in 6..8 -> Season.Summer\n+    in 9..11 -> Season.Autumn\n+    else -> Season.Winter\n+}\n+\n+fun isGrowingSeason(month: Int) = month in 3..10\n",
        ),
        FileChange(
            "CHANGELOG.md", 4, 0,
            "@@ -1,3 +1,7 @@\n # Changelog\n \n+## 1.4.0\n+- Planting calendar knows all four seasons\n+- Smaller release bundle\n+\n ## 1.3.0\n",
        ),
        // A binary file: no text diff. The thread window offers to view it in the room.
        FileChange(MODEL_FILE, 0, 0, ""),
    )

    const val DONE_COMMAND = "./build release"
    const val DONE_COMMAND_OUTPUT =
        "Compiling garden-planner 1.4.0\nRunning 48 tests\n48 passed, 0 failed\nBundle written to build/out/garden-planner-1.4.0.zip (412 KB)\n"
}
