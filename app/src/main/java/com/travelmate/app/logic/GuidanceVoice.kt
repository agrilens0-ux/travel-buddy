package com.travelmate.app.logic

/**
 * What to say, and when, while someone is guided along a saved route. Pure rules, so the screen and the background service speak the same way
 * and the words can be tested. One call per new position; it remembers what it has already said so nothing is repeated.
 */
class GuidanceVoice(private val route: Route) {
    enum class Kind { NONE, FAR, NEAR, ARRIVED, OFF_ROUTE, BACK_ON_ROUTE }

    data class Say(val kind: Kind, val text: String)

    private var spokenFar = -1
    private var spokenNear = -1
    private var arrivedSaid = false
    private var offSaid = false

    fun next(p: Guidance.Progress): Say {
        if (p.arrived) {
            if (arrivedSaid) return NONE_SAY
            arrivedSaid = true
            return Say(Kind.ARRIVED, "You have arrived")
        }
        if (p.offRoute) {
            if (offSaid) return NONE_SAY
            offSaid = true
            return Say(Kind.OFF_ROUTE, "You are off the route. Go back to the line, or open Travel Buddy to get a new route")
        }
        val back = offSaid
        offSaid = false
        val step = route.steps.getOrNull(p.stepIndex) ?: return NONE_SAY
        return when {
            p.toNextM < NEAR_M && spokenNear != p.stepIndex -> { spokenNear = p.stepIndex; spokenFar = p.stepIndex; Say(Kind.NEAR, step.text) }
            spokenFar != p.stepIndex && p.toNextM >= NEAR_M -> { spokenFar = p.stepIndex; Say(Kind.FAR, "In ${Routing.distanceText(p.toNextM)}, ${step.text}") }
            back -> Say(Kind.BACK_ON_ROUTE, "Back on the route")
            else -> NONE_SAY
        }
    }

    companion object {
        /** Closer than this to the next turn: say the instruction itself, and buzz. */
        const val NEAR_M = 40.0
        private val NONE_SAY = Say(Kind.NONE, "")

        /** The one line shown in the notification: what to do next, and how far. */
        fun notificationLine(route: Route, p: Guidance.Progress): Pair<String, String> {
            if (p.arrived) return "You have arrived" to ""
            if (p.offRoute) return "Off the route" to "${Routing.distanceText(p.offRouteM)} away. Go back to the line."
            val step = route.steps.getOrNull(p.stepIndex)?.text ?: "Follow the route"
            return step to "in ${Routing.distanceText(p.toNextM)} · ${Routing.distanceText(p.remainingM)} left"
        }
    }
}
