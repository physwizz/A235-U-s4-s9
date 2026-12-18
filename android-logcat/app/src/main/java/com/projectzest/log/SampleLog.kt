package com.projectzest.log

/** لوج تجريبي صغير (threadtime) لزرار "جرّب لوج تجريبي": كراش NPE وكراش تاني وتحذير frames. مفيش بيانات حقيقية فيه. */
object SampleLog {
    private const val P = "4821  4821"

    val TEXT: String = listOf(
        "12-11 10:21:05.101  $P E AndroidRuntime: FATAL EXCEPTION: main",
        "12-11 10:21:05.101  $P E AndroidRuntime: Process: com.example.demo, PID: 4821",
        "12-11 10:21:05.101  $P E AndroidRuntime: java.lang.NullPointerException: Attempt to invoke virtual method 'int java.lang.String.length()' on a null object reference",
        "12-11 10:21:05.101  $P E AndroidRuntime: \tat com.example.demo.ProfileFragment.render(ProfileFragment.kt:42)",
        "12-11 10:21:05.101  $P E AndroidRuntime: \tat com.example.demo.ProfileFragment.onViewCreated(ProfileFragment.kt:27)",
        "12-11 10:21:05.101  $P E AndroidRuntime: \tat androidx.fragment.app.Fragment.performViewCreated(Fragment.java:3128)",
        "12-11 10:21:05.101  $P E AndroidRuntime: \tat android.os.Looper.loop(Looper.java:288)",
        "12-11 10:22:40.500  $P I Choreographer: Skipped 87 frames!  The application may be doing too much work on its main thread.",
        "12-11 10:24:12.870  4821  5010 E AndroidRuntime: FATAL EXCEPTION: pool-2-thread-1",
        "12-11 10:24:12.870  4821  5010 E AndroidRuntime: Process: com.example.demo, PID: 4821",
        "12-11 10:24:12.870  4821  5010 E AndroidRuntime: java.lang.IndexOutOfBoundsException: Index: 3, Size: 3",
        "12-11 10:24:12.870  4821  5010 E AndroidRuntime: \tat java.util.ArrayList.get(ArrayList.java:437)",
        "12-11 10:24:12.870  4821  5010 E AndroidRuntime: \tat com.example.demo.SyncWorker.merge(SyncWorker.kt:88)",
        "12-11 10:24:12.870  4821  5010 E AndroidRuntime: \tat com.example.demo.SyncWorker.run(SyncWorker.kt:61)",
    ).joinToString("\n")
}
