package com.ytnx.app.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

/**
 * MutableState ที่เขียนค่าลงที่เก็บถาวรทุกครั้งที่เปลี่ยน
 * ใช้แทน remember { mutableStateOf(...) } เมื่อค่าต้องรอดข้ามการปิดแอป
 */
class PersistedState<T>(initial: T, private val onWrite: (T) -> Unit) : MutableState<T> {
    private val inner = mutableStateOf(initial)

    override var value: T
        get() = inner.value
        set(newValue) {
            inner.value = newValue
            onWrite(newValue)
        }

    override fun component1(): T = value

    override fun component2(): (T) -> Unit = { value = it }
}
