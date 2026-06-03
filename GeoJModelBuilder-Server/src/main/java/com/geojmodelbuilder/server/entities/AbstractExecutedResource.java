package com.geojmodelbuilder.server.entities;

import java.util.ArrayList;
import java.util.List;

import com.geojmodelbuilder.engine.impl.WorkflowExecutor.ExecutorStatus;

/**
 * AbstractExecutedResource类是用于表示执行中资源的抽象类，它继承自AbstractResource
 * 该类主要用于跟踪资源的执行状态，包括成功、失败和正在运行的进程
 */
public class AbstractExecutedResource extends AbstractResource {

    // status字段存储当前资源的执行状态
    private ExecutorStatus status;
    // runningProcess列表用于跟踪当前正在运行的进程
    private List<String> runningProcess = new ArrayList<String>();
    // successList列表用于存储执行成功的进程
    private List<String> successList = new ArrayList<String>();
    // failureList列表用于存储执行失败的进程
    private List<String> failureList = new ArrayList<String>();

    /**
     * 获取当前资源的执行状态
     *
     * @return ExecutorStatus 当前资源的执行状态
     */
    public ExecutorStatus getStatus() {
        return this.status;
    }

    /**
     * 设置当前资源的执行状态
     *
     * @param status ExecutorStatus类型，表示当前资源的执行状态
     */
    public void setStatus(ExecutorStatus status) {
        this.status = status;
    }

    /**
     * 将指定的进程添加到成功列表中
     *
     * @param success 成功的进程名称
     */
    public void addSuccess(String success) {
        this.successList.add(success);
    }

    /**
     * 将指定的进程添加到失败列表中
     *
     * @param failure 失败的进程名称
     */
    public void addFailure(String failure) {
        this.failureList.add(failure);
    }

    /**
     * 将指定的进程添加到正在运行的列表中
     *
     * @param running 正在运行的进程名称
     */
    public void addRunning(String running) {
        this.runningProcess.add(running);
    }

    /**
     * 获取正在运行的进程列表
     *
     * @return List<String> 正在运行的进程列表
     */
    public List<String> getRunningProcess() {
        return runningProcess;
    }

    /**
     * 设置正在运行的进程列表
     *
     * @param runningProcess List<String>类型，表示新的正在运行的进程列表
     */
    public void setRunningProcess(List<String> runningProcess) {
        this.runningProcess = runningProcess;
    }

    /**
     * 获取执行成功的进程列表
     *
     * @return List<String> 执行成功的进程列表
     */
    public List<String> getSuccessList() {
        return successList;
    }

    /**
     * 设置执行成功的进程列表
     *
     * @param successList List<String>类型，表示新的执行成功的进程列表
     */
    public void setSuccessList(List<String> successList) {
        this.successList = successList;
    }

    /**
     * 获取执行失败的进程列表
     *
     * @return List<String> 执行失败的进程列表
     */
    public List<String> getFailureList() {
        return failureList;
    }

    /**
     * 设置执行失败的进程列表
     *
     * @param failureList List<String>类型，表示新的执行失败的进程列表
     */
    public void setFailureList(List<String> failureList) {
        this.failureList = failureList;
    }
}
