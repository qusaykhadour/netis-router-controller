package com.qusay.netiscontroller.ui.demo

/** Preview is a presentation mode, never an authenticated router session. */
enum class DemoStage {
    LIVE, ENTERING, ACTIVE;

    val sample: DemoRouterFixtures? get() = if (this == ACTIVE) DemoRouterFixtures else null

    // Select lazily: in particular, the draining state must never fall back to Login.
    internal inline fun route(live: () -> Unit, preview: (DemoRouterFixtures?) -> Unit) {
        when (this) {
            LIVE -> live()
            ENTERING, ACTIVE -> preview(sample)
        }
    }
}
