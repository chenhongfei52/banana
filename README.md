# Log Agent

基于 Flume 架构的高性能日志收集代理。

## 架构设计

```
┌─────────┐     ┌─────────┐     ┌─────────┐
│  Source │ ──> │ Channel │ ──> │   Sink  │
│ (采集)  │     │ (缓冲)  │     │ (输出)  │
└─────────┘     └─────────┘     └─────────┘
```

- **Source**: 负责从数据源采集日志
- **Channel**: 作为 Source 和 Sink 之间的缓冲区
- **Sink**: 负责将日志输出到目标

## 已实现组件

### Source
| 类型 | 类名 | 说明 |
|------|------|------|
| exec | ExecSource | 执行命令并采集输出 (如 `tail -F`) |
| spooldir | SpoolingDirSource | 监控目录，读取新增文件 |

### Channel
| 类型 | 类名 | 说明 |
|------|------|------|
| memory | MemoryChannel | 内存缓冲通道 |

### Sink
| 类型 | 类名 | 说明 |
|------|------|------|
| logger | LoggerSink | 输出到日志 |
| kafka | KafkaSink | 输出到 Kafka |

## 快速开始

### 编译

```bash
mvn clean package
```

### 运行

```bash
# 使用配置文件
java -jar target/log-agent-1.0.0.jar agent.properties

# 使用默认配置
java -jar target/log-agent-1.0.0.jar
```

## 配置说明

配置文件示例 (`agent.properties`):

```properties
# Agent 名称
agent.name=log-agent-1

# Source 配置
source.type=exec
source.name=tail-source
source.command=tail -F /var/log/app.log

# Channel 配置
channel.type=memory
channel.name=main-channel
channel.capacity=10000

# Sink 配置
sink.type=logger
sink.name=logger-sink
```

### Source 配置

#### ExecSource
```properties
source.type=exec
source.command=tail -F /var/log/app.log
```

#### SpoolingDirSource
```properties
source.type=spooldir
source.directory=/var/log/input
source.pattern=.*\.log
source.pollInterval=1000
```

### Sink 配置

#### LoggerSink
```properties
sink.type=logger
```

#### KafkaSink
```properties
sink.type=kafka
sink.bootstrapServers=localhost:9092
sink.topic=log-events
```

## 项目结构

```
src/main/java/com/logagent/
├── LogAgent.java          # 主启动类
├── config/
│   ├── AgentConfig.java   # 配置模型
│   ├── ConfigLoader.java  # 配置加载器
│   └── ComponentFactory.java # 组件工厂
├── event/
│   └── Event.java         # 事件实体
├── source/
│   ├── Source.java        # Source 接口
│   ├── ExecSource.java    # 命令执行源
│   └── SpoolingDirSource.java # 目录监控源
├── channel/
│   ├── Channel.java       # Channel 接口
│   └── MemoryChannel.java # 内存通道
└── sink/
    ├── Sink.java          # Sink 接口
    ├── LoggerSink.java    # 日志输出
    └── KafkaSink.java     # Kafka 输出
```

## 扩展开发

### 添加新的 Source

1. 实现 `Source` 接口
2. 在 `ComponentFactory` 中注册

```java
public class MySource implements Source {
    private Channel channel;

    @Override
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    @Override
    public void start() {
        // 启动采集逻辑
    }

    @Override
    public void stop() {
        // 停止采集
    }

    @Override
    public String getName() {
        return "my-source";
    }
}
```

### 添加新的 Sink

1. 实现 `Sink` 接口
2. 在 `ComponentFactory` 中注册

## 技术栈

- Java 11
- SLF4J + Logback (日志)
- Maven (构建)

## License

MIT
