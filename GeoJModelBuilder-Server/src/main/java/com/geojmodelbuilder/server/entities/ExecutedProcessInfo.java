package com.geojmodelbuilder.server.entities;

import java.util.Date;

import javax.persistence.*;

import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * query the process execution information throw the task id and process id.
 *
 * @author Da
 */

/**
 * ExecutedProcessInfo 实体类用于存储已执行流程的详细信息
 * 该类主要用于通过任务ID和流程ID查询流程执行的相关数据
 */
@Entity
@Table(name = "executed_process_info")
public class ExecutedProcessInfo {

    /**
     * 数据库自动生成的唯一记录ID，作为主键
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    /**
     * 与当前流程关联的任务ID
     */
    @Column(name = "taskId")
    private String taskId;

    /**
     * 流程执行后的输出结果
     */
    private String output;

    /**
     * 当前流程的唯一标识符
     */
    private String processId;

    /**
     * 标记该流程是否成功执行
     */
    private boolean succeeded;

    /**
     * 流程开始执行的时间戳
     */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSZ", timezone = "UTC")

    private Date startTime;

    /**
     * 流程结束执行的时间戳
     */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSZ", timezone = "UTC")
    private Date endTime;

    /**
     * 存储流程描述的XML文本内容
     * 使用@Lob注解表示这是一个大文本字段
     * length=512 表示最大存储长度为512字符
     */
    @Lob
    @Column(length = 512)
    private String xmlText;

    /**
     * 存储流程执行期间发生的错误信息
     * 使用@Lob注解表示这是一个大文本字段
     * length=512 表示最大存储长度为512字符
     */
    @Lob
    @Column(length = 512)
    private String errInfo;


    @Column(name = "progress")
    private Integer progress; // 0 - 100 执行百分比

    @Column(name = "statusMessage")
    private String statusMessage; // 当前进度的描述


    /**
     * 多对一映射关系：多个流程可以属于同一个工作流任务
     * 关联到ExecutedWorkflowInfo实体
     * cascade = CascadeType.ALL 表示级联所有操作
     * optional = false 表示该关联不能为空
     * insertable = false, updatable = false 表示不能直接修改此字段，只能通过外键关联更新
     * name = "taskId" 表示在数据库中使用taskId字段进行关联
     * referencedColumnName = "taskId" 表示关联到ExecutedWorkflowInfo表的taskId字段
     */
    @ManyToOne(cascade = CascadeType.ALL, optional = false)
    @JoinColumn(name = "taskId", referencedColumnName = "taskId", insertable = false, updatable = false)
    private ExecutedWorkflowInfo workflowInfo;

    /**
     * 获取流程描述的XML文本
     *
     * @return 返回流程的XML字符串
     */
    public String getXmlText() {
        return xmlText;
    }

    /**
     * 设置流程描述的XML文本
     *
     * @param xmlText 要设置的XML字符串
     */
    public void setXmlText(String xmlText) {
        this.xmlText = xmlText;
    }

    /**
     * 获取当前流程的唯一标识符
     *
     * @return 返回流程ID
     */
    public String getProcessId() {
        return processId;
    }

    /**
     * 设置当前流程的唯一标识符
     *
     * @param processId 要设置的流程ID
     */
    public void setProcessId(String processId) {
        this.processId = processId;
    }

    /**
     * 获取与当前流程绑定的任务ID
     *
     * @return 返回任务ID
     */
    public String getTaskId() {
        return taskId;
    }

    /**
     * 设置与当前流程绑定的任务ID
     *
     * @param taskId 要设置的任务ID
     */
    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    /**
     * 判断当前流程是否执行成功
     *
     * @return 如果成功返回true，否则返回false
     */
    public boolean isSucceeded() {
        return succeeded;
    }

    /**
     * 设置流程执行的成功状态
     *
     * @param succeeded 成功状态值（true/false）
     */
    public void setSucceeded(boolean succeeded) {
        this.succeeded = succeeded;
    }

    /**
     * 获取流程的开始执行时间
     *
     * @return 返回Date对象，表示流程开始时间
     */
    public Date getStartTime() {
        return startTime;
    }

    /**
     * 设置流程的开始执行时间
     *
     * @param startTime Date对象，表示要设置的开始时间
     */
    public void setStartTime(Date startTime) {
        this.startTime = startTime;
    }

    /**
     * 获取流程的结束执行时间
     *
     * @return 返回Date对象，表示流程结束时间
     */
    public Date getEndTime() {
        return endTime;
    }

    /**
     * 设置流程的结束执行时间
     *
     * @param endTime Date对象，表示要设置的结束时间
     */
    public void setEndTime(Date endTime) {
        this.endTime = endTime;
    }

    /**
     * 获取流程执行期间产生的错误信息
     *
     * @return 返回错误信息字符串
     */
    public String getErrInfo() {
        return errInfo;
    }

    /**
     * 设置流程执行期间产生的错误信息
     *
     * @param errInfo 错误信息字符串
     */
    public void setErrInfo(String errInfo) {
        this.errInfo = errInfo;
    }

    /**
     * 获取流程执行后输出的结果数据
     *
     * @return 返回输出结果字符串
     */
    public String getOutput() {
        return output;
    }

    /**
     * 设置流程执行后输出的结果数据
     *
     * @param output 输出结果字符串
     */
    public void setOutput(String output) {
        this.output = output;
    }

    /**
     * 新增：存储工作流执行结果的完整 JSON 文本（WPS 2.0 模式）
     * - 使用 @Lob 表示大字段
     * - length = 8192：可以根据 JSON 大小适当调整
     */
    @Lob
    @Column(length = 8192)
    private String jsonText;

    /**
     * 新增：表示该条记录使用的执行模式
     * - 可能的取值: "1.0" (XML/WPS 1.0) 或 "2.0" (JSON/WPS 2.0)
     * - length = 10 足够存储 "1.0" 或 "2.0"
     */
    @Column(length = 10)
    private String version;

    public String getJsonText() {
        return jsonText;
    }

    public void setJsonText(String jsonText) {
        this.jsonText = jsonText;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

}

