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
    fun onEvent(body: String) {
        if (engine.state == GameEngine.State.STOPPED && engine.network?.isAlive() == true && isTimeout(lastDisconnectRequest, sec = 25)) {
            lastDisconnectRequest = System.currentTimeMillis()
            engine.send<UIButtonTriggerRequest>{ itemId = "logout" }
        }
    }
}
/** @m9w/darkorbit-cli-client
 * mzTrhMWvaFdkjZxMLFZuHj993n3XpZilvWVkMf1OGV9mT5re8dSpnELRN+2cO2gCx3+EPi7cZmj3tRdmZkKXi6AdLdZYbiBJpIjH
 * D8KeBnTaWmi2k40WiNJ0yQQfIMWhjPnNsDpHHV5XSMeLMJfSX0MTBNoUWEyvqqsSikN/s6QVUkgFJA3t1g3QInu3xSlhxTZrHYpo
 * 8dfKrDxs74sfntIstyUtXV1eKtOMO/GTRIXSjynW4y+/vKL70VcRv3ZokZTVLsax7IaPdWn5TkAhLbkZ/uf7nYoj5QX7uCbh0EEL
 * 3dHOg2APTqvrqAvF4cu9JgNpzuTNspPKyu+hF3kFCq0rz+7Wcl4vNVmcNnzgdO2zWWkiK5DGOvc7cXOPI/eX2ZpMzr0jP77KrRDB
 * C/qH78KQWGMjxdIGtMhLHizdSHiqzva2cqFDY18TDykriJIxD6hlOFI2GH5PzcecHFJjzdvS+uLci9WyO+Ie17Nbud5G/SBK/hAH
 * QWPxcGrMrH3KbqWOTnEf8WBD+0L0OWlpwdLsdDOvNtl1f3muHHBNwPWhKfFQjn8WFox5SIiNyHs5e//f4gUDOLo1RU4afHkDQRw6
 * +jqdqQ9AlhCIkzoxILUvCwiaRDiXHNciQjlLbBJj49RYMVqgIqaWlwAk5/YiOIVMc4lddiaoKYGBbA0uQtc=
 * */