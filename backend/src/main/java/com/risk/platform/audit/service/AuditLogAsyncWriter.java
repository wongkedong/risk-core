package com.risk.platform.audit.service;

import com.risk.platform.audit.entity.SysAuditLogEntity;
import com.risk.platform.audit.mapper.mysql.SysAuditLogMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 有界异步审计写库器：核心 2 / 最大 4 / 队列 500，满载或异常仅 WARN 丢弃，绝不阻塞业务线程。
 */
@Service
public class AuditLogAsyncWriter {

    private static final Logger log = LoggerFactory.getLogger(AuditLogAsyncWriter.class);
    private static final int CORE_POOL_SIZE = 2;
    private static final int MAX_POOL_SIZE = 4;
    private static final int QUEUE_CAPACITY = 500;

    private final SysAuditLogMapper auditLogMapper;
    private final ThreadPoolExecutor executor;

    @Autowired
    public AuditLogAsyncWriter(SysAuditLogMapper auditLogMapper) {
        this(auditLogMapper, createExecutor());
    }

    AuditLogAsyncWriter(SysAuditLogMapper auditLogMapper, ThreadPoolExecutor executor) {
        this.auditLogMapper = auditLogMapper;
        this.executor = executor;
    }

    public void submit(SysAuditLogEntity entry) {
        if (entry == null) {
            return;
        }
        try {
            executor.execute(() -> persist(entry));
        } catch (RejectedExecutionException ex) {
            log.warn("审计异步队列已关闭或已满，丢弃记录 category={} action={}",
                    entry.getCategory(), entry.getAction());
        } catch (Exception ex) {
            log.warn("审计任务提交失败，丢弃记录 category={} action={}",
                    entry.getCategory(), entry.getAction(), ex);
        }
    }

    private void persist(SysAuditLogEntity entry) {
        try {
            auditLogMapper.insert(entry);
        } catch (Exception ex) {
            log.warn("审计日志异步落库失败，已丢弃 category={} action={}",
                    entry.getCategory(), entry.getAction(), ex);
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
    }

    private static ThreadPoolExecutor createExecutor() {
        AtomicInteger index = new AtomicInteger(1);
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "audit-async-" + index.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
        RejectedExecutionHandler discardHandler = (runnable, pool) ->
                log.warn("审计异步队列已满或线程池已关闭(active={}, queue={})，丢弃记录",
                        pool.getActiveCount(), pool.getQueue().size());
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
                CORE_POOL_SIZE, MAX_POOL_SIZE, 60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY), threadFactory, discardHandler);
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
}
