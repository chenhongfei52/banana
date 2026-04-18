package com.logagent.sink;

import com.logagent.channel.Channel;
import com.logagent.event.Event;
import com.logagent.util.JsonUtil;
import com.logagent.util.RateLimiter;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 高性能 Kafka Sink 实现，支持：
 * - 令牌桶速率限制
 * - 批次发送
 * - 可配置 linger.ms
 * - JSON 格式化输出
 */
public class KafkaSink implements Sink {
    private static final Logger logger = LoggerFactory.getLogger(KafkaSink.class);

    private final String name;
    private final String topic;
    private final String bootstrapServers;
    private final int batchSize;
    private final long lingerMs;
    private final String acks;
    private final int rateLimit;
    private final String jsonFieldFilePath;
    private final String jsonFieldLineNumber;
    private final String jsonFieldTimestamp;
    private final String jsonFieldMessage;

    private Channel channel;
    private Thread workerThread;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private KafkaProducer<String, String> kafkaProducer;
    private RateLimiter rateLimiter;

    // Statistics
    private final AtomicLong totalSent = new AtomicLong(0);
    private final AtomicLong totalFailed = new AtomicLong(0);
    private long lastReportTime = System.currentTimeMillis();
    private long lastReportSent = 0;

    public KafkaSink(String bootstrapServers, String topic) {
        this("kafka-sink", bootstrapServers, topic, 100, 5, "1", 10000,
             "filePath", "lineNumber", "timestamp", "message");
    }

    public KafkaSink(String name, String bootstrapServers, String topic,
                     int batchSize, long lingerMs, String acks, int rateLimit) {
        this(name, bootstrapServers, topic, batchSize, lingerMs, acks, rateLimit,
             "filePath", "lineNumber", "timestamp", "message");
    }

    public KafkaSink(String name, String bootstrapServers, String topic,
                     int batchSize, long lingerMs, String acks, int rateLimit,
                     String jsonFieldFilePath, String jsonFieldLineNumber,
                     String jsonFieldTimestamp, String jsonFieldMessage) {
        this.name = name;
        this.bootstrapServers = bootstrapServers;
        this.topic = topic;
        this.batchSize = batchSize;
        this.lingerMs = lingerMs;
        this.acks = acks;
        this.rateLimit = rateLimit;
        this.jsonFieldFilePath = jsonFieldFilePath;
        this.jsonFieldLineNumber = jsonFieldLineNumber;
        this.jsonFieldTimestamp = jsonFieldTimestamp;
        this.jsonFieldMessage = jsonFieldMessage;
    }

    @Override
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    @Override
    public void start() {
        if (running.compareAndSet(false, true)) {
            initKafkaProducer();
            rateLimiter = new RateLimiter(rateLimit, rateLimit);
            workerThread = new Thread(this::runWorker, "kafka-sink-worker-" + name);
            workerThread.setDaemon(true);
            workerThread.start();
            logger.info("KafkaSink [{}] started: topic={}, servers={}, batchSize={}, lingerMs={}, rateLimit={}/s",
                    name, topic, bootstrapServers, batchSize, lingerMs, rateLimit);
        }
    }

    private void initKafkaProducer() {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.ACKS_CONFIG, acks);
        props.put(ProducerConfig.BATCH_SIZE_CONFIG, batchSize);
        props.put(ProducerConfig.LINGER_MS_CONFIG, lingerMs);
        props.put(ProducerConfig.MAX_REQUEST_SIZE_CONFIG, 1048576);
        props.put(ProducerConfig.RETRIES_CONFIG, 3);
        props.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 30000);
        kafkaProducer = new KafkaProducer<>(props);
        logger.info("KafkaSink [{}] producer initialized: bootstrapServers={}", name, bootstrapServers);
    }

    private void runWorker() {
        List<Event> batch = new ArrayList<>(batchSize);

        while (running.get()) {
            try {
                Event event = channel.poll(100, TimeUnit.MILLISECONDS);
                if (event != null) {
                    batch.add(event);

                    // Send when batch is full or linger time exceeded
                    if (batch.size() >= batchSize) {
                        sendBatch(batch);
                        batch.clear();
                    }
                } else {
                    // Timeout - send whatever we have
                    if (!batch.isEmpty()) {
                        sendBatch(batch);
                        batch.clear();
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                logger.error("KafkaSink [{}] error in worker: {}", name, e.getMessage());
            }
        }

        // Flush remaining events on shutdown
        if (!batch.isEmpty()) {
            try {
                sendBatch(batch);
            } catch (Exception e) {
                logger.error("KafkaSink [{}] failed to flush remaining batch: {}", name, e.getMessage());
            }
        }

        closeProducer();
        logger.info("KafkaSink [{}] worker thread stopped. Total sent: {}, failed: {}",
                name, totalSent.get(), totalFailed.get());
    }

    private void sendBatch(List<Event> batch) {
        for (Event event : batch) {
            try {
                // Apply rate limiting
                if (rateLimiter != null) {
                    rateLimiter.acquire(1);
                }

                String json = formatAsJson(event);
                ProducerRecord<String, String> record = new ProducerRecord<>(topic, json);
                kafkaProducer.send(record);
                totalSent.incrementAndGet();

            } catch (Exception e) {
                totalFailed.incrementAndGet();
                logger.error("KafkaSink [{}] failed to send event: {}", name, e.getMessage());
            }
        }

        // Log statistics periodically
        long now = System.currentTimeMillis();
        if (now - lastReportTime >= 5000) {
            long periodSent = totalSent.get() - lastReportSent;
            long rate = periodSent * 1000 / (now - lastReportTime);
            logger.info("KafkaSink [{}]: sent={}, failed={}, rate={}/s, channel_size={}",
                    name, totalSent.get(), totalFailed.get(), rate, channel.size());
            lastReportTime = now;
            lastReportSent = totalSent.get();
        }
    }

    private String formatAsJson(Event event) {
        String filePath = event.getHeader("file");
        String lineNumberStr = event.getHeader("line");
        long lineNumber = lineNumberStr != null ? Long.parseLong(lineNumberStr) : 0;
        long timestamp = event.getTimestamp();
        String message = event.getBody();

        return JsonUtil.toJson(filePath, lineNumber, timestamp, message,
                jsonFieldFilePath, jsonFieldLineNumber, jsonFieldTimestamp, jsonFieldMessage);
    }

    @Override
    public void stop() {
        if (running.compareAndSet(true, false)) {
            if (workerThread != null) {
                workerThread.interrupt();
                try {
                    workerThread.join(5000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            logger.info("KafkaSink [{}] stopped", name);
        }
    }

    @Override
    public void process() throws InterruptedException {
        if (channel == null) {
            throw new IllegalStateException("Channel not set");
        }
        Event event = channel.take();
        if (event != null) {
            sendBatch(List.of(event));
        }
    }

    private void closeProducer() {
        if (kafkaProducer != null) {
            try {
                kafkaProducer.flush();
                kafkaProducer.close(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                logger.warn("KafkaSink [{}] error closing producer: {}", name, e.getMessage());
            }
            kafkaProducer = null;
        }
    }

    @Override
    public String getName() {
        return name;
    }

    public String getTopic() {
        return topic;
    }

    public String getBootstrapServers() {
        return bootstrapServers;
    }

    public boolean isRunning() {
        return running.get();
    }

    public long getTotalSent() {
        return totalSent.get();
    }

    public long getTotalFailed() {
        return totalFailed.get();
    }
}
