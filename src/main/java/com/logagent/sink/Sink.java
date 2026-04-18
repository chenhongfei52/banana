package com.logagent.sink;

import com.logagent.channel.Channel;

/**
 * Sink接口 - 负责将日志输出到目标
 */
public interface Sink {
    /**
     * 设置关联的Channel
     */
    void setChannel(Channel channel);

    /**
     * 启动Sink
     */
    void start();

    /**
     * 停止Sink
     */
    void stop();

    /**
     * 处理单个事件
     */
    void process() throws InterruptedException;

    /**
     * 获取Sink名称
     */
    String getName();
}
