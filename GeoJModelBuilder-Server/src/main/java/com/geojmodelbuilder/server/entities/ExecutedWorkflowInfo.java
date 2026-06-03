package com.geojmodelbuilder.server.entities;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.OneToMany;
import javax.persistence.Table;

import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * ExecutedWorkflowInfo 实体类用于存储已执行的工作流（workflow）信息。
 * 该类继承自 AbstractResource，并实现了 Serializable 接口，
 * 表示它是一个可序列化、并可作为资源使用的对象。
 * <p>
 * 此类通过 JPA 注解映射到数据库表 executed_workflow_info，
 * 主要用于记录某个工作流任务的完整执行过程及其结果。
 */
@Entity
@Table(name = "executed_workflow_info")
public class ExecutedWorkflowInfo extends AbstractResource implements Serializable {

    /**
     * 序列化版本ID，用于保证不同版本间的兼容性
     */
    private static final long serialVersionUID = 1L;

    /**
     * 数据库主键，唯一标识每一条工作流执行记录
     * GenerationType.IDENTITY 表示由数据库自动递增生成主键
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
     * 指向模板工作流的ID（如果存在的话）
     * 用于关联该执行工作流对应的模板定义
     */
    private String templateId;

    /**
     * 执行任务的唯一标识符，表示当前工作流属于哪个任务
     */
    @Column(name = "taskId")
    private String taskId;

    /**
     * 标记该工作流是否成功执行完成
     */
    private boolean succeeded;

    /**
     * 工作流开始执行的时间戳
     * 使用 @JsonFormat 注解来格式化 JSON 输出中的日期时间格式
     */
    @JsonFormat
    private Date startTime;

    /**
     * 工作流结束执行的时间戳
     * 同样使用 @JsonFormat 注解进行格式化输出
     */
    @JsonFormat
    private Date endTime;

    /**
     * 存储工作流定义的 XML 文本内容
     * 使用 @Lob 注解表示这是一个大文本字段
     * length=512 表示最大存储长度为512字符
     */
    @Lob
    @Column(length = 512)
    private String xmlText;

    /**
     * 存储工作流执行过程中发生的错误信息
     * 如果工作流执行失败，errInfo 将包含具体的错误描述
     */
    @Lob
    @Column(length = 512)
    private String errInfo;

    /**
     * 一对多关系映射：一个工作流可以包含多个流程（process）
     * cascade = CascadeType.ALL 表示级联所有操作（保存、更新、删除等）
     * fetch = FetchType.EAGER 表示在加载工作流时立即获取其所有流程信息
     */
    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private List<ExecutedProcessInfo> processInfos = new ArrayList<ExecutedProcessInfo>();

    /**
     * 获取工作流的XML定义文本
     *
     * @return 返回工作流定义的XML字符串
     */
    public String getXmlText() {
        return xmlText;
    }

    /**
     * 设置工作流的XML定义文本
     *
     * @param xmlText 要设置的XML字符串
     */
    public void setXmlText(String xmlText) {
        this.xmlText = xmlText;
    }

    /**
     * 获取指向模板工作流的ID（如果有）
     *
     * @return 返回模板工作流ID字符串
     */
    public String getTemplateId() {
        return templateId;
    }

    /**
     * 设置指向模板工作流的ID
     *
     * @param templateId 要设置的模板工作流ID字符串
     */
    public void setTemplateId(String templateId) {
        this.templateId = templateId;
    }

    /**
     * 获取与当前工作流绑定的任务ID
     *
     * @return 返回任务ID字符串
     */
    public String getTaskId() {
        return taskId;
    }

    /**
     * 设置与当前工作流绑定的任务ID
     *
     * @param taskId 要设置的任务ID字符串
     */
    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    /**
     * 判断当前工作流是否执行成功
     *
     * @return 如果成功返回true，否则返回false
     */
    public boolean isSucceeded() {
        return succeeded;
    }

    /**
     * 设置工作流执行的成功状态
     *
     * @param succeeded 成功状态值（true/false）
     */
    public void setSucceeded(boolean succeeded) {
        this.succeeded = succeeded;
    }

    /**
     * 获取工作流的开始执行时间
     *
     * @return 返回Date对象，表示工作流开始时间
     */
    public Date getStartTime() {
        return startTime;
    }

    /**
     * 设置工作流的开始执行时间
     *
     * @param startTime Date对象，表示要设置的开始时间
     */
    public void setStartTime(Date startTime) {
        this.startTime = startTime;
    }

    /**
     * 获取工作流的结束执行时间
     *
     * @return 返回Date对象，表示工作流结束时间
     */
    public Date getEndTime() {
        return endTime;
    }

    /**
     * 设置工作流的结束执行时间
     *
     * @param endTime Date对象，表示要设置的结束时间
     */
    public void setEndTime(Date endTime) {
        this.endTime = endTime;
    }

    /**
     * 获取与当前工作流相关的所有流程执行信息列表
     *
     * @return 返回ExecutedProcessInfo对象的列表
     */
    public List<ExecutedProcessInfo> getProcessInfos() {
        return processInfos;
    }

    /**
     * 设置与当前工作流相关的所有流程执行信息列表
     *
     * @param processInfos ExecutedProcessInfo对象的列表
     */
    public void setProcessInfos(List<ExecutedProcessInfo> processInfos) {
        this.processInfos = processInfos;
    }

    /**
     * 获取工作流执行期间产生的错误信息
     *
     * @return 返回错误信息字符串
     */
    public String getErrInfo() {
        return errInfo;
    }

    /**
     * 设置工作流执行期间产生的错误信息
     *
     * @param errInfo 错误信息字符串
     */
    public void setErrInfo(String errInfo) {
        this.errInfo = errInfo;
    }

    // 新增的 JSON 描述字段
    @Lob
    @Column(length = 8192)  // 根据 JSON 大小适当调整
    private String jsonText;

    // getter & setter for jsonText
    public String getJsonText() {
        return jsonText;
    }

    public void setJsonText(String jsonText) {
        this.jsonText = jsonText;
    }

    /*
     * 表示流程描述版本类型
     * 用于区分是基于 WPS 1.0 的 XML，还是 WPS 2.0 的 JSON
     *
     */
    @Column(length = 10)
    private String version; // 值可能为 "1.0" 或 "2.0"

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

}
