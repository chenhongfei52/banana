package com.logagent.source;

import com.logagent.channel.Channel;

/**
 * Source接口 - 负责从数据源采集日志
 */
public interface Source {
    /**
     * 设置关联的Channel
     */
    void setChannel(Channel channel);

    /**
     * 启动Source
     */
    void start();

    /**
     * 停止Source
     */
    void stop();

    /**
     * 获取Source名称
     */
    String getName();
}
