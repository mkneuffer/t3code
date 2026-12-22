package com.mkneuffer.neuffxrcode.data.demo

/**
 * The fictional work demo mode shows: two small projects in plain words, so what each agent is
 * doing and why it stopped is clear without knowing the code. Nothing here names a real product,
 * person or service.
 */
object DemoScenario {
    const val PROJECT_ID = "demo-project"
    const val PROJECT_TITLE = "Garden Planner app"
    const val SHOP_PROJECT_ID = "demo-project-shop"
    const val SHOP_PROJECT_TITLE = "Seed Shop website"

    val PROJECTS = listOf(PROJECT_ID to PROJECT_TITLE, SHOP_PROJECT_ID to SHOP_PROJECT_TITLE)

    /** What each demo project is, in one line, for someone who has never seen it. */
    val PROJECT_BLURBS = mapOf(
        PROJECT_TITLE to "A phone app that tells gardeners what to plant, and when.",
        SHOP_PROJECT_TITLE to "The online shop where people buy seeds.",
    )

    const val APPROVAL = "demo-approval"
    const val QUESTION = "demo-question"
    const val FAILED = "demo-failed"
    const val DONE = "demo-done"
    const val RUNNING = "demo-running"

    const val APPROVAL_REQUEST = "demo-request-approval"
    const val QUESTION_REQUEST = "demo-request-question"
    const val QUESTION_ID = "date-format"

    const val APPROVAL_TITLE = "Add a planting calendar"
    const val RUNNING_TITLE = "Make plant search faster"
    const val DONE_TITLE = "Design a raised bed in 3D"
    const val QUESTION_TITLE = "Show delivery dates at checkout"
    const val FAILED_TITLE = "Fix the order export"

    fun projectOf(threadId: String): String =
        if (threadId == QUESTION || threadId == FAILED) SHOP_PROJECT_ID else PROJECT_ID

    const val AGENT_A = "Agent A"
    const val AGENT_B = "Agent B"

    val DATE_FORMATS = listOf(
        "Day Month Year" to "14 March 2027",
        "Month Day Year" to "March 14, 2027",
        "Year-Month-Day" to "2027-03-14",
    )

    /** What the user asked for at the start of each thread. */
    val REQUESTS = mapOf(
        APPROVAL to "Add a calendar that shows what to plant each month.",
        RUNNING to "Searching for a plant feels slow. Can you speed it up?",
        DONE to "Design a raised bed in 3D so people can see it before they build it.",
        QUESTION to "Show customers when their seeds will arrive.",
        FAILED to "The order export mixes up its columns. Please fix it.",
    )

    const val APPROVAL_TEXT = "The calendar screen is ready. It still needs a place to keep the planting dates."
    const val QUESTION_LEAD = "Checkout can now work out the delivery date. One thing is up to you before I finish."

    const val APPROVAL_PROMPT = "May I add a new table to the app's database for the planting calendar?"
    const val APPROVAL_REASON = "I stopped to ask because it changes the database. It only adds one table; nothing that is already there is changed or removed."
    const val APPROVED_REPLY = "Done. The planting calendar is in the app and all 48 checks pass."
    const val DECLINED_REPLY = "Understood. I left the database as it was and paused the calendar work."

    const val QUESTION_TEXT = "How should delivery dates look at checkout?"
    fun answeredReply(answer: String) = "Thanks. Checkout now shows delivery dates as $answer."

    const val FAILED_TEXT =
        "I could not finish. The order export still puts its columns in a different order each time, " +
            "and 2 of 48 checks fail because of it. I stopped before changing the file format, since " +
            "that would affect anyone who already uses the export."

    const val DONE_TEXT = "The raised bed is modelled in 3D and added to the app's preview. Open this thread and press " +
        "View in room to see it in front of you. Pinch it to turn it or make it bigger."

    const val REPLY_TEXT = "Got it. I will pick that up now and report back when it is done."

    /** Steps between two pieces of [STREAM]. */
    const val STREAM_PACE = 12L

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
            "src/preview/raised-bed.kt", 6, 1,
            "@@ -4,4 +4,9 @@\n val raisedBed = Bed(\n-    shape = Shape.Flat,\n+    shape = Shape.Raised,\n+    lengthCm = 200,\n+    widthCm = 80,\n+    heightCm = 45,\n+    plants = listOf(Plant.Thyme, Plant.Sage, Plant.Rosemary),\n+    model = \"garden-bed.glb\",\n )\n",
        ),
        FileChange(
            "CHANGELOG.md", 3, 0,
            "@@ -1,3 +1,6 @@\n # Changelog\n \n+## 1.4.0\n+- See a raised bed in 3D before you build it\n+\n ## 1.3.0\n",
        ),
        // A binary file: no text diff. The thread window offers to view it in the room.
        FileChange(MODEL_FILE, 0, 0, ""),
    )

    const val DONE_COMMAND = "./build preview"
    const val DONE_COMMAND_OUTPUT =
        "Compiling garden-planner 1.4.0\nChecking preview/garden-bed.glb: 200 x 80 x 45 cm, ok\nRunning 48 tests\n48 passed, 0 failed\n"
}
