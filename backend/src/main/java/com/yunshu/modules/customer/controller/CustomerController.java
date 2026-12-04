package com.yunshu.modules.customer.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.customer.dto.CustomerQuery;
import com.yunshu.modules.customer.dto.CustomerSaveRequest;
import com.yunshu.modules.customer.dto.CustomerStatusRequest;
import com.yunshu.modules.customer.service.CustomerMatchService;
import com.yunshu.modules.customer.service.CustomerService;
import com.yunshu.modules.customer.vo.CustomerCreditVO;
import com.yunshu.modules.customer.vo.CustomerMatchVO;
import com.yunshu.modules.customer.vo.CustomerPageVO;
import com.yunshu.modules.customer.vo.CustomerSalespersonResolveVO;
import com.yunshu.modules.customer.vo.CustomerVO;
import com.yunshu.modules.customer.vo.RouteOptionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** 客户管理：档案、授信、发货人、使用范围、合同、开单匹配 */
@Tag(name = "客户管理-客户档案")
@RestController
@RequestMapping("/api/v1/customer/archives")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;
    private final CustomerMatchService customerMatchService;

    @Operation(summary = "客户分页：管理范围内 + 可使用客户；支持表头 f_ 筛选、排序与合计")
    @GetMapping("/page")
    public ApiResult<CustomerPageVO> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(customerService.page(CustomerQuery.from(params)));
    }

    @Operation(summary = "客户详情（含发货人/使用机构/业务员绑定/合同/授信）")
    @GetMapping("/{id}")
    public ApiResult<CustomerVO> detail(@PathVariable Long id) {
        return ApiResult.ok(customerService.detail(id));
    }

    @Operation(summary = "客户授信使用情况")
    @GetMapping("/{id}/credit")
    public ApiResult<CustomerCreditVO> credit(@PathVariable Long id) {
        return ApiResult.ok(customerService.credit(id));
    }

    @Operation(summary = "客户新增（编码服务端生成）")
    @PostMapping
    public ApiResult<Long> create(@RequestBody @Valid CustomerSaveRequest request) {
        return ApiResult.ok(customerService.create(request));
    }

    @Operation(summary = "客户编辑（仅管理范围内）")
    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable Long id, @RequestBody @Valid CustomerSaveRequest request) {
        customerService.update(id, request);
        return ApiResult.ok();
    }

    @Operation(summary = "客户启用/停用")
    @PutMapping("/{id}/status")
    public ApiResult<Void> status(@PathVariable Long id, @RequestBody @Valid CustomerStatusRequest request) {
        customerService.updateStatus(id, request.getStatus());
        return ApiResult.ok();
    }

    @Operation(summary = "客户删除（有运单引用时拒绝）")
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        customerService.delete(id);
        return ApiResult.ok();
    }

    @Operation(summary = "开单客户匹配：发货人或电话任一命中，返回全部可用客户")
    @GetMapping("/match")
    public ApiResult<CustomerMatchVO> match(@RequestParam(required = false) String senderName,
                                            @RequestParam(required = false) String senderPhone) {
        return ApiResult.ok(customerMatchService.match(senderName, senderPhone));
    }

    @Operation(summary = "按客户 + 线路链路解析业务员；命中后开单页锁定")
    @GetMapping("/{id}/salesperson")
    public ApiResult<CustomerSalespersonResolveVO> salesperson(@PathVariable Long id,
                                                               @RequestParam(required = false) List<String> routeKeys) {
        return ApiResult.ok(customerService.resolveSalesperson(id, routeKeys));
    }

    @Operation(summary = "业务员绑定线路下拉")
    @GetMapping("/route-options")
    public ApiResult<List<RouteOptionVO>> routeOptions(@RequestParam(required = false) String keyword) {
        return ApiResult.ok(customerService.routeOptions(keyword));
    }

    @Operation(summary = "上传月结合同（jpg/png/pdf，≤10MB）")
    @PostMapping("/{id}/contracts")
    public ApiResult<com.yunshu.modules.customer.vo.CustomerContractVO> uploadContract(
            @PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(customerService.uploadContract(id, file));
    }

    @Operation(summary = "查看月结合同")
    @GetMapping("/contracts/{fileId}")
    public ResponseEntity<Resource> viewContract(@PathVariable Long fileId) {
        CustomerService.ContractContent content = customerService.loadContract(fileId);
        Resource resource = new FileSystemResource(content.path());
        String encoded = URLEncoder.encode(content.originalName() == null ? "contract" : content.originalName(),
                StandardCharsets.UTF_8).replace("+", "%20");
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(content.contentType());
        } catch (Exception ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(content.path().toFile().length())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"contract\"; filename*=UTF-8''" + encoded)
                .body(resource);
    }

    @Operation(summary = "删除月结合同")
    @DeleteMapping("/contracts/{fileId}")
    public ApiResult<Void> deleteContract(@PathVariable Long fileId) {
        customerService.deleteContract(fileId);
        return ApiResult.ok();
    }
}
