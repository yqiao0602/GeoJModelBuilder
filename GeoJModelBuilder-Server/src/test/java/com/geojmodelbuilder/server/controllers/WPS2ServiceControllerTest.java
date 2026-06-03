package com.geojmodelbuilder.server.controllers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.geojmodelbuilder.core.resource.ogc.wps2.WPS2Process;
import com.geojmodelbuilder.core.resource.ogc.wps2.WPS2Service;
import com.geojmodelbuilder.server.ServerResponse;
import com.geojmodelbuilder.server.entities.WPSProcessRepository;
import com.geojmodelbuilder.server.entities.WPSProcessSimple;
import com.geojmodelbuilder.server.entities.WPSServiceRepository;
import com.geojmodelbuilder.server.entities.WPSServiceSimple;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.*;
import org.springframework.test.context.junit4.SpringRunner;

import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * WPS2ServiceController 单元测试类。
 * 通过 spy controller + mock WPS2Service 来隔离远端依赖。
 */
@RunWith(SpringRunner.class)
public class WPS2ServiceControllerTest {

    @InjectMocks
    @Spy
    private WPS2ServiceController controller;

    @Mock
    private WPSServiceRepository wpsRepository;

    @Mock
    private WPSProcessRepository processRepository;

    @Mock
    private WPS2Service mockWps2Service;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        // 将所有 createWPS2Service 调用替换为返回 mock 对象
        doReturn(mockWps2Service).when(controller).createWPS2Service(anyString());
    }

    // ==================== add ====================

    /**
     * TC01: 远端服务解析失败，返回 400
     */
    @Test
    public void testAdd_ServiceParseFailed() {
        String serviceUrl = "http://invalid.url";
        when(mockWps2Service.parseService()).thenReturn(false);
        when(mockWps2Service.getErrors())
                .thenReturn(Collections.singletonList("Failed to fetch processes: HTTP 404"));

        ServerResponse response = controller.add(serviceUrl);

        assertNotNull(response);
        assertEquals(400, response.getStatus());
        assertEquals("失败", response.getMsg());
    }

    /**
     * TC02: 远端返回空 process 列表，仍然正常保存
     */
    @Test
    public void testAdd_EmptyProcessList() {
        String serviceUrl = "http://valid.url";
        when(mockWps2Service.parseService()).thenReturn(true);
        when(mockWps2Service.getProcesses()).thenReturn(Collections.emptyList());

        WPSServiceSimple savedService = new WPSServiceSimple();
        savedService.setId(1);
        savedService.setUrl(serviceUrl);
        savedService.setVersion("2.0");
        when(wpsRepository.save(any(WPSServiceSimple.class))).thenReturn(savedService);

        ServerResponse response = controller.add(serviceUrl);

        assertNotNull(response);
        assertEquals(200, response.getStatus());
        assertEquals("成功", response.getMsg());
        assertEquals(Integer.valueOf(1), response.getDetail());
        // 验证没有保存任何 Process
        verify(processRepository, never()).saveAll(any());
    }

    /**
     * TC03: 正常流程，成功添加服务和 processes
     */
    @Test
    public void testAdd_Successful() {
        String serviceUrl = "http://valid.url";

        // Mock WPS2Service 返回一个 process
        when(mockWps2Service.parseService()).thenReturn(true);

        WPS2Process mockProc = mock(WPS2Process.class);
        when(mockProc.getProcessId()).thenReturn("testProc");

        // 构造一个 JSON description
        ObjectNode descNode = MAPPER.createObjectNode();
        descNode.put("id", "testProc");
        descNode.put("title", "Test Process");
        when(mockProc.getJsonDescription()).thenReturn(descNode);

        when(mockWps2Service.getProcesses()).thenReturn(Collections.singletonList(mockProc));

        WPSServiceSimple savedService = new WPSServiceSimple();
        savedService.setId(1);
        savedService.setUrl(serviceUrl);
        savedService.setVersion("2.0");
        when(wpsRepository.save(any(WPSServiceSimple.class))).thenReturn(savedService);

        ServerResponse response = controller.add(serviceUrl);

        assertNotNull(response);
        assertEquals(200, response.getStatus());
        assertEquals("成功", response.getMsg());
        assertEquals(Integer.valueOf(1), response.getDetail());
        // 验证 process 被保存
        verify(processRepository).saveAll(anyList());
    }

    // ==================== all ====================

    /**
     * TC04: 没有可用服务时返回提示信息
     */
    @Test
    public void testAll_NoServices() {
        when(wpsRepository.findAll()).thenReturn(null);

        ServerResponse response = controller.all();

        assertEquals(200, response.getStatus());
        assertEquals("当前没有可用的服务", response.getDetail());
    }

    /**
     * TC05: 正常返回所有服务，jsonText 应被清空
     */
    @Test
    public void testAll_WithServices() {
        WPSServiceSimple svc = new WPSServiceSimple();
        svc.setId(1);
        svc.setUrl("http://example.com");
        WPSProcessSimple proc = new WPSProcessSimple();
        proc.setName("testProc");
        proc.setJsonText("some large json");
        svc.setProcesses(new HashSet<>(Collections.singletonList(proc)));

        when(wpsRepository.findAll()).thenReturn(Collections.singletonList(svc));

        ServerResponse response = controller.all();

        assertEquals(200, response.getStatus());
        // jsonText 应该被清空以减少响应体
        assertNull(proc.getJsonText());
    }

    // ==================== processByName ====================

    /**
     * TC06: 流程不存在时返回 400
     */
    @Test
    public void testProcessByName_NotFound() {
        when(processRepository.findProcessByName("nonexistent")).thenReturn(null);

        ServerResponse response = controller.processByName("nonexistent");

        assertEquals(400, response.getStatus());
    }

    /**
     * TC07: 流程存在时返回其 JSON 描述
     */
    @Test
    public void testProcessByName_Found() {
        WPSProcessSimple proc = new WPSProcessSimple();
        proc.setName("testProc");
        proc.setJsonText("{\"id\":\"testProc\"}");
        when(processRepository.findProcessByName("testProc")).thenReturn(proc);

        ServerResponse response = controller.processByName("testProc");

        assertEquals(200, response.getStatus());
        assertEquals("{\"id\":\"testProc\"}", response.getDetail());
    }

    // ==================== processUpdate ====================

    /**
     * TC08: 更新不存在的流程返回 400
     */
    @Test
    public void testProcessUpdate_NotFound() {
        when(processRepository.findProcessByName("nonexistent")).thenReturn(null);

        ServerResponse response = controller.processUpdate("nonexistent", "{\"id\":\"test\",\"title\":\"T\"}");

        assertEquals(400, response.getStatus());
    }

    /**
     * TC09: 更新时 JSON 缺少必填字段返回 400
     */
    @Test
    public void testProcessUpdate_InvalidJson() {
        WPSProcessSimple proc = new WPSProcessSimple();
        proc.setName("testProc");
        when(processRepository.findProcessByName("testProc")).thenReturn(proc);

        // 缺少 title 字段
        ServerResponse response = controller.processUpdate("testProc", "{\"id\":\"test\"}");

        assertEquals(400, response.getStatus());
    }

    /**
     * TC10: 成功更新流程 JSON
     */
    @Test
    public void testProcessUpdate_Success() {
        WPSProcessSimple proc = new WPSProcessSimple();
        proc.setName("testProc");
        when(processRepository.findProcessByName("testProc")).thenReturn(proc);

        ServerResponse response = controller.processUpdate("testProc",
                "{\"id\":\"testProc\",\"title\":\"Updated Title\"}");

        assertEquals(200, response.getStatus());
        assertEquals("testProc", response.getDetail());
        verify(processRepository).save(proc);
    }
}
