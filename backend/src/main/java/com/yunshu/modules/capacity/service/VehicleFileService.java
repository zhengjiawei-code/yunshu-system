package com.yunshu.modules.capacity.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.capacity.constant.VehicleDocType;
import com.yunshu.modules.capacity.entity.SysVehicleFile;
import com.yunshu.modules.capacity.mapper.SysVehicleFileMapper;
import com.yunshu.modules.capacity.support.VehicleFileStorage;
import com.yunshu.modules.capacity.vo.VehicleFileVO;
import com.yunshu.modules.capacity.vo.VehicleOcrResultVO;
import com.yunshu.modules.transport.entity.SysDriver;
import com.yunshu.modules.transport.entity.SysVehicle;
import com.yunshu.modules.transport.mapper.SysDriverMapper;
import com.yunshu.modules.transport.mapper.SysVehicleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 运力证件/照片文件：上传落盘、按登录态鉴权读取、OCR 占位。
 * 车辆与司机档案共用（doc_type 区分），文件被引用或上传人本人可读。
 */
@Service
@RequiredArgsConstructor
public class VehicleFileService {

    private final SysVehicleFileMapper fileMapper;

    private final SysVehicleMapper vehicleMapper;

    private final SysDriverMapper driverMapper;

    private final VehicleFileStorage storage;

    private final VehicleDocOcrService ocrService;

    public record FileContent(Path path, String contentType, String originalName) {
    }

    @Transactional(rollbackFor = Exception.class)
    public VehicleFileVO upload(MultipartFile file, String docType, String side) {
        DataScopeContext context = requireLogin();
        if (context.getDeptId() == null) {
            throw new BizException(403, "当前账号未分配主机构，不能上传证件");
        }
        String normalizedDoc = VehicleDocType.normalize(docType);
        if (!VehicleDocType.isValid(normalizedDoc)) {
            throw new BizException("证件类型不合法");
        }
        String normalizedSide = VehicleDocType.normalizeSide(normalizedDoc, side);
        if (!VehicleDocType.isValidSide(normalizedDoc, normalizedSide)) {
            throw new BizException("证件正反面参数不合法");
        }
        VehicleFileStorage.StoredFile stored = storage.store(file,
                VehicleDocType.isDriverDoc(normalizedDoc) ? "driver" : "vehicle");

        SysVehicleFile entity = new SysVehicleFile();
        entity.setDocType(normalizedDoc);
        entity.setSide(normalizedSide);
        entity.setOriginalName(stored.originalName());
        entity.setRelativePath(stored.relativePath());
        entity.setContentType(stored.contentType());
        entity.setFileSize(stored.size());
        entity.setOcrStatus(3);
        entity.setDeptId(context.getDeptId());
        entity.setCreateBy(context.getUserId());
        entity.setCreateTime(LocalDateTime.now());
        fileMapper.insert(entity);
        return toVO(entity);
    }

    public FileContent load(Long id) {
        DataScopeContext context = requireLogin();
        SysVehicleFile file = require(id);
        if (!referencedByVehicle(id) && !referencedByDriver(id)
                && !Objects.equals(file.getCreateBy(), context.getUserId())) {
            throw new BizException(403, "无权查看该证件文件");
        }
        Path path = storage.resolve(file.getRelativePath());
        String contentType = file.getContentType() == null || file.getContentType().isBlank()
                ? storage.contentTypeOfPath(file.getRelativePath()) : file.getContentType();
        return new FileContent(path, contentType, file.getOriginalName());
    }

    public VehicleOcrResultVO ocr(Long id) {
        requireLogin();
        require(id);
        return ocrService.recognize(id);
    }

    private SysVehicleFile require(Long id) {
        SysVehicleFile file = id == null ? null : fileMapper.selectById(id);
        if (file == null) {
            throw new BizException(404, "证件文件不存在或已删除");
        }
        return file;
    }

    private boolean referencedByVehicle(Long fileId) {
        QueryWrapper<SysVehicle> wrapper = new QueryWrapper<>();
        wrapper.and(w -> w.eq("driver_license_front_file_id", fileId)
                .or().eq("driver_license_back_file_id", fileId)
                .or().eq("vehicle_license_front_file_id", fileId)
                .or().eq("vehicle_license_back_file_id", fileId)
                .or().eq("front_photo_file_id", fileId)
                .or().eq("rear_photo_file_id", fileId)
                .or().eq("whole_photo_file_id", fileId)
                .or().eq("transport_permit_file_id", fileId));
        Long count = vehicleMapper.selectCount(wrapper);
        return count != null && count > 0;
    }

    /** 司机档案引用的证件/照片：被任意司机引用即可读 */
    private boolean referencedByDriver(Long fileId) {
        QueryWrapper<SysDriver> wrapper = new QueryWrapper<>();
        wrapper.and(w -> w.eq("id_card_front_file_id", fileId)
                .or().eq("id_card_back_file_id", fileId)
                .or().eq("license_front_file_id", fileId)
                .or().eq("license_back_file_id", fileId));
        Long count = driverMapper.selectCount(wrapper);
        return count != null && count > 0;
    }

    private DataScopeContext requireLogin() {
        DataScopeContext context = DataScopeContext.current();
        if (context == null || context.getUserId() == null) {
            throw new BizException(401, "登录已失效，请重新登录");
        }
        return context;
    }

    private VehicleFileVO toVO(SysVehicleFile file) {
        VehicleFileVO vo = new VehicleFileVO();
        vo.setId(file.getId());
        vo.setDocType(file.getDocType());
        vo.setSide(file.getSide());
        vo.setOriginalName(file.getOriginalName());
        vo.setContentType(file.getContentType());
        vo.setFileSize(file.getFileSize());
        vo.setOcrStatus(file.getOcrStatus());
        vo.setCreateTime(file.getCreateTime());
        return vo;
    }
}
