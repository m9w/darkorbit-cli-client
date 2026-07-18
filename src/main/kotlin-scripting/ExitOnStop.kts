import com.darkorbit.UIButtonTriggerRequest
import com.github.m9w.client.GameEngine
import com.github.m9w.context.context
import com.github.m9w.feature.annotations.OnEvent
import com.github.m9w.feature.annotations.SystemEvents
import com.github.m9w.util.isTimeout

class ExitOnStopModule {
    private val engine: GameEngine by context
    private var lastDisconnectRequest = 0L

    @OnEvent(SystemEvents.ON_STATE_CHANGED)
    fun onEvent() {
        if (engine.state == GameEngine.State.STOPPED && engine.network?.isAlive() == true && isTimeout(lastDisconnectRequest, sec = 25)) {
            lastDisconnectRequest = System.currentTimeMillis()
            engine.send<UIButtonTriggerRequest>{ itemId = "logout" }
        }
    }
}
/** @m9w/darkorbit-cli-client
 * CPlEaXrDFuAKGom+ripk/vT/T6S8Bd9OIDqPfZxpuF0Rb3gAjkIAkImG0U1Ou0hPw+zHC6CPMp99cX1L3ZZz9nQtbPGqTtdoPY2k
 * N12rQlpBykpMCU6J4CIvXYr5yQVIIzimrFH+H7lLlstaxX8f0nAus1GbJ6bBv6pOlDFrimr41y1KjDyAlqaZ2m13xK29clB0FLul
 * Fm2fKHFlZ08f9j6pgy+iITOrtwjq1LC9ILdtP3HpByNcegZ/3OnCX0LEvwiHfPxwt9lGTAw6LoI4N5/YnvMsdoLtYy+kCCHJNEGt
 * CAGkWz9wBNtY8xTFtcASgnHi2nazS9DgiI4S8qcCEjIXhTbbmFazMif7N6/VvUXOCONjaDZAff9SK1q2IGg8pDEsoNrj4psyHIPL
 * RA5h1h5tkKDkGerP6yzu9YKBayjq/UOt54bPI2Hg6ivyfKjoYRrBIYnFjjTOYMCmhaUy3/N7D8L8QXyxw8ELWaSMFrYOZy1quiwD
 * cZrJUAb+PtouQmLZx3qLHbH+6U4sEKdDLUUChjQDID6m8f2xhTH0sPZUiNUy44ATFuTF9YY1nWMXP3sD/1YDyKm/HqgzMQKQRXqw
 * tPk+q1octeLgDu1g4UAZapG8SAqM2w1OPzVVisrH/csykVffS359g1ULY5zzb+x97KJRNMvD0LSJn+5XWNo=
 * */