package com.yunshu.modules.print.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.print.dto.MachineConfigSaveRequest;
import com.yunshu.modules.print.entity.SysPrintMachineConfig;
import com.yunshu.modules.print.service.PrintMachineConfigService;
import com.yunshu.modules.print.vo.MachineConfigVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

/**
 * 本机打印机配置：机器识别全部后端自动。
 * machine_key 只写 HttpOnly cookie，绝不返回给页面。
 */
@Tag(name = "开单打印-本机打印机")
@RestController
@RequestMapping("/api/v1/print/machine-config")
@RequiredArgsConstructor
public class PrintMachineConfigController {

    public static final String MACHINE_COOKIE = "ys_print_machine";

    private final PrintMachineConfigService machineService;

    @Operation(summary = "自动识别本机并返回打印机（不返回机器标识）")
    @GetMapping
    public ApiResult<MachineConfigVO> get(
            @CookieValue(name = MACHINE_COOKIE, required = false) String cookieKey,
            @RequestParam(required = false) String machineKey,
            @RequestParam(required = false) String fingerprint,
            @RequestParam(required = false) String lodopVersion,
            @RequestParam(required = false) List<String> printers,
            HttpServletResponse response) {
        SysPrintMachineConfig config = machineService.resolve(cookieKey, machineKey, fingerprint, lodopVersion);
        writeCookie(response, config.getMachineKey());
        return ApiResult.ok(machineService.toVO(config, printers));
    }

    @Operation(summary = "保存本机打印机（前端不传机器标识）")
    @PutMapping
    public ApiResult<MachineConfigVO> save(
            @CookieValue(name = MACHINE_COOKIE, required = false) String cookieKey,
            @RequestBody MachineConfigSaveRequest request,
            HttpServletResponse response) {
        SysPrintMachineConfig config = machineService.save(cookieKey, request);
        writeCookie(response, config.getMachineKey());
        return ApiResult.ok(machineService.toVO(config, request.getPrinters()));
    }

    private void writeCookie(HttpServletResponse response, String machineKey) {
        ResponseCookie cookie = ResponseCookie.from(MACHINE_COOKIE, machineKey)
                .httpOnly(true)
                .path("/")
                .maxAge(Duration.ofDays(365))
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
