package com.logagent.channel;

import com.logagent.event.Event;

import java.util.concurrent.TimeUnit;

/**
 * Channel接口 - 作为Source和Sink之间的缓冲区
 */
public interface Channel {
    /**
     * 将事件放入Channel
     */
    void put(Event event) throws InterruptedException;

    /**
     * 从Channel取出事件（阻塞）
     */
    Event take() throws InterruptedException;

    /**
     * 从Channel取出事件（带超时，非阻塞）
     *
     * @param timeout 最大等待时间
     * @param unit 时间单位
     * @return 事件，若超时则返回null
     */
    Event poll(long timeout, TimeUnit unit) throws InterruptedException;

    /**
     * 启动Channel
     */
    void start();

    /**
     * 停止Channel
     */
    void stop();

    /**
     * 获取当前Channel中的事件数量
     */
    int size();

    /**
     * 获取Channel名称
     */
    String getName();
}
