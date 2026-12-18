package com.yunshu.modules.customer.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.common.filter.TextFilterMode;
import com.yunshu.modules.customer.dto.CustomerQuery;
import com.yunshu.modules.customer.dto.CustomerSaveRequest;
import com.yunshu.modules.customer.entity.BizCustomer;
import com.yunshu.modules.customer.entity.BizCustomerContractFile;
import com.yunshu.modules.customer.entity.BizCustomerSalesperson;
import com.yunshu.modules.customer.entity.BizCustomerSender;
import com.yunshu.modules.customer.entity.BizCustomerUseDept;
import com.yunshu.modules.customer.entity.BizSalesperson;
import com.yunshu.modules.customer.mapper.BizCustomerContractFileMapper;
import com.yunshu.modules.customer.mapper.BizCustomerMapper;
import com.yunshu.modules.customer.mapper.BizCustomerSalespersonMapper;
import com.yunshu.modules.customer.mapper.BizCustomerSenderMapper;
import com.yunshu.modules.customer.mapper.BizCustomerUseDeptMapper;
import com.yunshu.modules.customer.mapper.BizSalespersonMapper;
import com.yunshu.modules.customer.support.CustomerContractStorage;
import com.yunshu.modules.customer.vo.CustomerContractVO;
import com.yunshu.modules.customer.vo.CustomerCreditVO;
import com.yunshu.modules.customer.vo.CustomerMatchVO;
import com.yunshu.modules.customer.vo.CustomerPageVO;
import com.yunshu.modules.customer.vo.CustomerSalespersonResolveVO;
import com.yunshu.modules.customer.vo.CustomerSalespersonVO;
import com.yunshu.modules.customer.vo.CustomerSenderVO;
import com.yunshu.modules.customer.vo.CustomerVO;
import com.yunshu.modules.customer.vo.RouteOptionVO;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.yunshu.modules.system.route.entity.SysRoute;
import com.yunshu.modules.system.route.entity.SysRouteTransfer;
import com.yunshu.modules.system.route.mapper.SysRouteMapper;
import com.yunshu.modules.system.route.mapper.SysRouteTransferMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 客户主数据：CRUD、发货人、使用范围、合同、业务员绑定、开单匹配与自动建档。
 * 客户表豁免数据权限，所有可见性必须经过 CustomerScopeService 显式判断。
 */
@Service
@RequiredArgsConstructor
public class CustomerService {

    private static final int NATURE_PERSONAL = 1;
    private static final int NATURE_ENTERPRISE = 2;
    private static final int USE_SCOPE_SUBTREE = 3;
    private static final int USE_SCOPE_SPECIFIED = 4;

    private final BizCustomerMapper customerMapper;
    private final BizCustomerSenderMapper senderMapper;
    private final BizCustomerUseDeptMapper useDeptMapper;
    private final BizCustomerSalespersonMapper customerSalespersonMapper;
    private final BizCustomerContractFileMapper contractFileMapper;
    private final BizSalespersonMapper salespersonMapper;
    private final BizWaybillMapper waybillMapper;
    private final SysDeptMapper deptMapper;
    private final SysRouteMapper routeMapper;
    private final SysRouteTransferMapper routeTransferMapper;
    private final UserOrgService userOrgService;
    private final CustomerScopeService scopeService;
    private final CustomerCreditService creditService;
    private final CustomerNoGenerator noGenerator;
    private final CustomerMatchService matchService;
    private final CustomerContractStorage contractStorage;

    /* ---------------- 查询 ---------------- */

    @DS("slave")
    public CustomerPageVO page(CustomerQuery query) {
        DataScopeContext context = scopeService.requireLogin();
        LambdaQueryWrapper<BizCustomer> wrapper = buildListWrapper(query, context);
        applySort(wrapper, query);
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 20 : Math.min(query.getPageSize(), 200);
        IPage<BizCustomer> page = customerMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);

        CustomerPageVO result = new CustomerPageVO();
        result.setRecords(page.getRecords().stream().map(item -> toVO(item, false)).toList());
        result.setTotal(page.getTotal());
        result.setSummary(creditSummary(query, context));
        return result;
    }

    /** 列表条件：数据可见性 + 表头列筛选（文本匹配模式与区间值） */
    private LambdaQueryWrapper<BizCustomer> buildListWrapper(CustomerQuery query, DataScopeContext context) {
        LambdaQueryWrapper<BizCustomer> wrapper = scopeService.visibleWrapper(context);
        Map<String, TextFilterMode> modes = TextFilterMode.parse(query.getFilterModes());
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(BizCustomer::getCustomerName, keyword)
                    .or().like(BizCustomer::getContactPhone, keyword)
                    .or().like(BizCustomer::getCustomerCode, keyword));
        }
        applyText(wrapper, BizCustomer::getCustomerCode, query.getCustomerCode(), modes, "customerCode");
        applyText(wrapper, BizCustomer::getCustomerName, query.getCustomerName(), modes, "customerName");
        applyText(wrapper, BizCustomer::getContactPhone, query.getContactPhone(), modes, "contactPhone");
        applyText(wrapper, BizCustomer::getCompanyName, query.getCompanyName(), modes, "companyName");
        applyText(wrapper, BizCustomer::getEmail, query.getEmail(), modes, "email");
        applyText(wrapper, BizCustomer::getContactName, query.getContactName(), modes, "contactName");
        applyText(wrapper, BizCustomer::getAddress, query.getAddress(), modes, "address");
        applyText(wrapper, BizCustomer::getRemark, query.getRemark(), modes, "remark");
        if (query.getCustomerNature() != null) {
            wrapper.eq(BizCustomer::getCustomerNature, query.getCustomerNature());
        }
        if (query.getCustomerType() != null) {
            wrapper.eq(BizCustomer::getCustomerType, query.getCustomerType());
        }
        if (query.getMemberLevel() != null) {
            wrapper.eq(BizCustomer::getMemberLevel, query.getMemberLevel());
        }
        if (query.getStatus() != null) {
            wrapper.eq(BizCustomer::getStatus, query.getStatus());
        }
        if (query.getUseScope() != null) {
            wrapper.eq(BizCustomer::getUseScope, query.getUseScope());
        }
        if (query.getMonthlyAllowed() != null) {
            wrapper.eq(BizCustomer::getMonthlyAllowed, query.getMonthlyAllowed());
        }
        if (query.getSigned() != null) {
            wrapper.eq(BizCustomer::getSigned, query.getSigned());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(BizCustomer::getDeptId, query.getDeptId());
        }
        if (query.getCreditLimitMin() != null) {
            wrapper.ge(BizCustomer::getCreditLimit, query.getCreditLimitMin());
        }
        if (query.getCreditLimitMax() != null) {
            wrapper.le(BizCustomer::getCreditLimit, query.getCreditLimitMax());
        }
        if (query.getUpdateTimeStart() != null) {
            wrapper.ge(BizCustomer::getUpdateTime, query.getUpdateTimeStart().atStartOfDay());
        }
        if (query.getUpdateTimeEnd() != null) {
            wrapper.lt(BizCustomer::getUpdateTime, query.getUpdateTimeEnd().plusDays(1).atStartOfDay());
        }
        if (query.getSignTimeStart() != null) {
            wrapper.ge(BizCustomer::getSignTime, query.getSignTimeStart());
        }
        if (query.getSignTimeEnd() != null) {
            wrapper.le(BizCustomer::getSignTime, query.getSignTimeEnd());
        }
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in(BizCustomer::getId, query.getIds());
        }
        return wrapper;
    }

    /** 文本列筛选：按 filterModes 选择的匹配方式落到 SQL */
    private void applyText(LambdaQueryWrapper<BizCustomer> wrapper,
                           SFunction<BizCustomer, ?> column,
                           String value,
                           Map<String, TextFilterMode> modes,
                           String field) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        String keyword = value.trim();
        TextFilterMode mode = TextFilterMode.modeOf(modes, field);
        switch (mode) {
            case EXACT -> wrapper.eq(column, keyword);
            case NE -> wrapper.ne(column, keyword);
            case LEFT -> wrapper.likeRight(column, keyword);
            case RIGHT -> wrapper.likeLeft(column, keyword);
            case BATCH -> {
                List<String> values = TextFilterMode.batchValues(keyword);
                if (!values.isEmpty()) {
                    wrapper.in(column, values);
                }
            }
            default -> wrapper.like(column, keyword);
        }
    }

    /** 排序白名单：只接受列表已声明的字段，其他值回落到默认排序 */
    private void applySort(LambdaQueryWrapper<BizCustomer> wrapper, CustomerQuery query) {
        SFunction<BizCustomer, ?> column = switch (query.getSortBy() == null ? "" : query.getSortBy()) {
            case "customerCode" -> BizCustomer::getCustomerCode;
            case "customerName" -> BizCustomer::getCustomerName;
            case "contactPhone" -> BizCustomer::getContactPhone;
            case "companyName" -> BizCustomer::getCompanyName;
            case "email" -> BizCustomer::getEmail;
            case "contactName" -> BizCustomer::getContactName;
            case "address" -> BizCustomer::getAddress;
            case "remark" -> BizCustomer::getRemark;
            case "customerNature" -> BizCustomer::getCustomerNature;
            case "customerType" -> BizCustomer::getCustomerType;
            case "memberLevel" -> BizCustomer::getMemberLevel;
            case "status" -> BizCustomer::getStatus;
            case "useScope" -> BizCustomer::getUseScope;
            case "monthlyAllowed" -> BizCustomer::getMonthlyAllowed;
            case "monthlyPeriod" -> BizCustomer::getMonthlyPeriod;
            case "signed" -> BizCustomer::getSigned;
            case "signTime" -> BizCustomer::getSignTime;
            case "contractValidFrom" -> BizCustomer::getContractValidFrom;
            case "contractValidTo" -> BizCustomer::getContractValidTo;
            case "deptName", "deptId" -> BizCustomer::getDeptId;
            case "creditLimit" -> BizCustomer::getCreditLimit;
            case "createTime" -> BizCustomer::getCreateTime;
            case "updateTime" -> BizCustomer::getUpdateTime;
            default -> null;
        };
        if (column == null) {
            wrapper.orderByDesc(BizCustomer::getUpdateTime).orderByDesc(BizCustomer::getId);
            return;
        }
        if ("desc".equalsIgnoreCase(query.getSortOrder())) {
            wrapper.orderByDesc(column);
        } else {
            wrapper.orderByAsc(column);
        }
        wrapper.orderByDesc(BizCustomer::getId);
    }

    /** 合计：当前筛选范围内的授信金额之和（creditUsed 由 CustomerCreditService 按运单实时计算，不在此汇总） */
    private Map<String, BigDecimal> creditSummary(CustomerQuery query, DataScopeContext context) {
        List<BizCustomer> rows = customerMapper.selectList(buildListWrapper(query, context)
                .select(BizCustomer::getCreditLimit));
        BigDecimal creditLimit = rows.stream()
                .filter(Objects::nonNull)
                .map(BizCustomer::getCreditLimit)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of("creditLimit", creditLimit);
    }

    @DS("slave")
    public CustomerVO detail(Long id) {
        BizCustomer customer = requireView(id);
        return toVO(customer, true);
    }

    @DS("slave")
    public CustomerCreditVO credit(Long id) {
        BizCustomer customer = requireView(id);
        return creditService.credit(customer);
    }

    @DS("slave")
    public List<RouteOptionVO> routeOptions(String keyword) {
        String text = StringUtils.hasText(keyword) ? keyword.trim() : null;
        List<RouteOptionVO> result = new ArrayList<>();
        routeMapper.selectList(Wrappers.<SysRoute>lambdaQuery()
                        .eq(SysRoute::getStatus, true)
                        .like(text != null, SysRoute::getRouteName, text)
                        .orderByAsc(SysRoute::getRouteName)
                        .last("LIMIT 200"))
                .forEach(item -> result.add(routeOption(1, item.getId(), item.getRouteCode(), item.getRouteName())));
        routeTransferMapper.selectList(Wrappers.<SysRouteTransfer>lambdaQuery()
                        .eq(SysRouteTransfer::getStatus, true)
                        .like(text != null, SysRouteTransfer::getRouteName, text)
                        .orderByAsc(SysRouteTransfer::getRouteName)
                        .last("LIMIT 200"))
                .forEach(item -> result.add(routeOption(2, item.getId(), item.getRouteCode(), item.getRouteName())));
        return result;
    }

    /* ---------------- 新增 / 编辑 / 状态 ---------------- */

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public Long create(CustomerSaveRequest request) {
        DataScopeContext context = scopeService.requireLogin();
        UserOrgService.UserOrg org = userOrgService.current();
        Long deptId = resolveDept(request.getDeptId(), org);
        validate(request, deptId);
        checkPhoneUnique(request.getContactPhone().trim(), null);

        BizCustomer customer = new BizCustomer();
        customer.setCustomerCode(noGenerator.next());
        applyFields(customer, request, deptId);
        customer.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        customer.setCreateBy(context.getUserId());
        customer.setCreateTime(LocalDateTime.now());
        customer.setUpdateBy(context.getUserId());
        try {
            customerMapper.insert(customer);
        } catch (DuplicateKeyException ex) {
            throw new BizException("客户电话已存在，请检查后重试");
        }
        replaceSenders(customer.getId(), deptId, request.getSenders(), context.getUserId());
        replaceUseDepts(customer.getId(), request);
        replaceSalespersons(customer.getId(), deptId, request.getSalespersons(), context.getUserId());
        return customer.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void update(Long id, CustomerSaveRequest request) {
        BizCustomer existing = requireManage(id);
        DataScopeContext context = scopeService.requireLogin();
        UserOrgService.UserOrg org = userOrgService.current();
        Long deptId = resolveDept(request.getDeptId() == null ? existing.getDeptId() : request.getDeptId(), org);
        validate(request, deptId);
        checkPhoneUnique(request.getContactPhone().trim(), id);

        BizCustomer customer = new BizCustomer();
        customer.setId(id);
        applyFields(customer, request, deptId);
        customer.setStatus(request.getStatus() == null ? existing.getStatus() : request.getStatus());
        customer.setUpdateBy(context.getUserId());
        customer.setUpdateTime(LocalDateTime.now());
        try {
            customerMapper.updateById(customer);
        } catch (DuplicateKeyException ex) {
            throw new BizException("客户电话已存在，请检查后重试");
        }
        replaceSenders(id, deptId, request.getSenders(), context.getUserId());
        replaceUseDepts(id, request);
        replaceSalespersons(id, deptId, request.getSalespersons(), context.getUserId());
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void updateStatus(Long id, Integer status) {
        requireManage(id);
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("客户状态不合法");
        }
        DataScopeContext context = scopeService.requireLogin();
        customerMapper.update(null, Wrappers.<BizCustomer>lambdaUpdate()
                .eq(BizCustomer::getId, id)
                .set(BizCustomer::getStatus, status)
                .set(BizCustomer::getUpdateBy, context.getUserId())
                .set(BizCustomer::getUpdateTime, LocalDateTime.now()));
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void delete(Long id) {
        requireManage(id);
        Long refs = waybillMapper.selectCount(Wrappers.<com.yunshu.modules.operation.entity.BizWaybill>lambdaQuery()
                .eq(com.yunshu.modules.operation.entity.BizWaybill::getCustomerId, id));
        if (refs != null && refs > 0) {
            throw new BizException("该客户已有运单引用，不能删除，请改为停用");
        }
        senderMapper.delete(Wrappers.<BizCustomerSender>lambdaQuery().eq(BizCustomerSender::getCustomerId, id));
        useDeptMapper.delete(Wrappers.<BizCustomerUseDept>lambdaQuery().eq(BizCustomerUseDept::getCustomerId, id));
        customerSalespersonMapper.delete(Wrappers.<BizCustomerSalesperson>lambdaQuery()
                .eq(BizCustomerSalesperson::getCustomerId, id));
        contractFileMapper.delete(Wrappers.<BizCustomerContractFile>lambdaQuery()
                .eq(BizCustomerContractFile::getCustomerId, id));
        customerMapper.deleteById(id);
    }

    /* ---------------- 开单：匹配 / 自动建档 / 业务员 ---------------- */

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public BizCustomer resolveForWaybill(Long customerId, String senderName, String senderPhone) {
        DataScopeContext context = scopeService.requireLogin();
        if (customerId != null) {
            BizCustomer customer = customerMapper.selectById(customerId);
            if (customer == null) {
                throw new BizException(422, "所选客户不存在，请重新选择");
            }
            if (!Integer.valueOf(1).equals(customer.getStatus())) {
                throw new BizException("所选客户已停用，请重新选择");
            }
            if (!scopeService.canUse(customer, context)) {
                throw new BizException(403, "当前机构无权使用该客户");
            }
            String phone = senderPhone == null ? "" : senderPhone.trim();
            // 开单页已加载客户后修改发货电话：只有新电话不属于该客户已有发货人/客户电话时，
            // 才按新电话视为另一个客户，不覆盖原客户档案。
            if (!phone.isEmpty() && !phone.equals(customer.getContactPhone())
                    && !senderPhoneExists(customer.getId(), phone)) {
                return autoCreate(senderName, phone, context);
            }
            return customer;
        }
        CustomerMatchVO matched = matchService.match(senderName, senderPhone);
        if (matched.getCandidates() != null && matched.getCandidates().size() > 1) {
            throw new BizException(409, "发货人匹配到多个客户，请先选择客户名称后再保存");
        }
        if (matched.getCandidates() != null && matched.getCandidates().size() == 1) {
            return customerMapper.selectById(matched.getCandidates().get(0).getId());
        }
        return autoCreate(senderName, senderPhone, context);
    }

    private BizCustomer autoCreate(String senderName, String senderPhone, DataScopeContext context) {
        String name = senderName == null ? "" : senderName.trim();
        String phone = senderPhone == null ? "" : senderPhone.trim();
        if (name.isEmpty() || phone.isEmpty()) {
            throw new BizException("发货人和发货电话不能为空，无法自动建档");
        }
        BizCustomer byPhone = customerMapper.selectOne(Wrappers.<BizCustomer>lambdaQuery()
                .eq(BizCustomer::getContactPhone, phone)
                .last("LIMIT 1"));
        if (byPhone != null) {
            if (!Integer.valueOf(1).equals(byPhone.getStatus())) {
                throw new BizException("该发货电话对应的客户已停用，不能开单");
            }
            if (!scopeService.canUse(byPhone, context)) {
                throw new BizException(403, "该发货电话对应的客户当前机构不可使用");
            }
            ensureSender(byPhone, name, phone, context);
            return byPhone;
        }
        // 同名不同电话视为不同客户：不再按名称判重，只有电话相同才复用
        BizCustomer customer = new BizCustomer();
        customer.setCustomerCode(noGenerator.next());
        customer.setCustomerName(name);
        customer.setCustomerNature(NATURE_PERSONAL);
        customer.setCustomerType(1);
        customer.setMemberLevel(0);
        customer.setContactName(name);
        customer.setContactPhone(phone);
        customer.setDeptId(context.getDeptId());
        customer.setUseScope(USE_SCOPE_SUBTREE);
        customer.setMonthlyAllowed(0);
        customer.setSigned(0);
        customer.setStatus(1);
        customer.setRemark("开单自动建档");
        customer.setCreateBy(context.getUserId());
        customer.setCreateTime(LocalDateTime.now());
        customer.setUpdateBy(context.getUserId());
        try {
            customerMapper.insert(customer);
        } catch (DuplicateKeyException ex) {
            BizCustomer existing = customerMapper.selectOne(Wrappers.<BizCustomer>lambdaQuery()
                    .eq(BizCustomer::getContactPhone, phone).last("LIMIT 1"));
            if (existing != null) {
                ensureSender(existing, name, phone, context);
                return existing;
            }
            throw new BizException("客户自动建档失败：客户电话已存在，请重试");
        }
        insertSender(customer.getId(), context.getDeptId(), name, phone, 1, 0, context.getUserId());
        return customer;
    }

    @DS("slave")
    public CustomerSalespersonResolveVO resolveSalesperson(Long customerId, List<String> routeKeys) {
        requireView(customerId);
        List<BizCustomerSalesperson> bindings = customerSalespersonMapper.selectList(
                Wrappers.<BizCustomerSalesperson>lambdaQuery()
                        .eq(BizCustomerSalesperson::getCustomerId, customerId)
                        .eq(BizCustomerSalesperson::getStatus, 1)
                        .orderByAsc(BizCustomerSalesperson::getSortOrder)
                        .orderByAsc(BizCustomerSalesperson::getId));
        if (bindings.isEmpty()) {
            return null;
        }
        BizCustomerSalesperson hit = null;
        if (routeKeys != null) {
            for (String key : routeKeys) {
                Integer scope = parseScope(key);
                Long routeId = parseRouteId(key);
                if (scope == null || routeId == null) {
                    continue;
                }
                hit = bindings.stream()
                        .filter(item -> Objects.equals(item.getRouteScope(), scope)
                                && Objects.equals(item.getRouteId(), routeId))
                        .findFirst().orElse(null);
                if (hit != null) {
                    break;
                }
            }
        }
        if (hit == null) {
            hit = bindings.stream()
                    .filter(item -> item.getRouteScope() == null && item.getRouteId() == null)
                    .findFirst().orElse(null);
        }
        if (hit == null) {
            return null;
        }
        BizSalesperson salesperson = salespersonMapper.selectById(hit.getSalespersonId());
        if (salesperson == null || !Integer.valueOf(1).equals(salesperson.getStatus())) {
            return null;
        }
        CustomerSalespersonResolveVO vo = new CustomerSalespersonResolveVO();
        vo.setSalespersonId(salesperson.getId());
        vo.setSalespersonName(salesperson.getSalespersonName());
        vo.setPhone(salesperson.getPhone());
        vo.setLocked(true);
        return vo;
    }

    /* ---------------- 合同 ---------------- */

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public CustomerContractVO uploadContract(Long customerId, MultipartFile file) {
        BizCustomer customer = requireManage(customerId);
        DataScopeContext context = scopeService.requireLogin();
        CustomerContractStorage.StoredFile stored = contractStorage.store(file);
        BizCustomerContractFile entity = new BizCustomerContractFile();
        entity.setCustomerId(customerId);
        entity.setOriginalName(stored.originalName());
        entity.setRelativePath(stored.relativePath());
        entity.setContentType(stored.contentType());
        entity.setFileSize(stored.size());
        entity.setUploadBy(context.getUserId());
        entity.setDeptId(customer.getDeptId());
        entity.setCreateTime(LocalDateTime.now());
        contractFileMapper.insert(entity);
        return toContractVO(entity);
    }

    @DS("slave")
    public ContractContent loadContract(Long fileId) {
        BizCustomerContractFile file = contractFileMapper.selectById(fileId);
        if (file == null) {
            throw new BizException(404, "合同文件不存在或已删除");
        }
        requireView(file.getCustomerId());
        Path path = contractStorage.resolve(file.getRelativePath());
        String contentType = StringUtils.hasText(file.getContentType())
                ? file.getContentType() : contractStorage.contentTypeOfPath(file.getRelativePath());
        return new ContractContent(path, contentType, file.getOriginalName());
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void deleteContract(Long fileId) {
        BizCustomerContractFile file = contractFileMapper.selectById(fileId);
        if (file == null) {
            throw new BizException(404, "合同文件不存在或已删除");
        }
        requireManage(file.getCustomerId());
        contractFileMapper.deleteById(fileId);
    }

    public record ContractContent(Path path, String contentType, String originalName) {
    }

    /* ---------------- 内部实现 ---------------- */

    private void applyFields(BizCustomer customer, CustomerSaveRequest request, Long deptId) {
        customer.setCustomerName(request.getCustomerName().trim());
        customer.setCustomerNature(request.getCustomerNature());
        customer.setCustomerType(request.getCustomerType());
        customer.setMemberLevel(request.getMemberLevel());
        customer.setCompanyName(request.getCustomerNature() == NATURE_ENTERPRISE
                ? trimToNull(request.getCompanyName()) : null);
        customer.setDeptId(deptId);
        customer.setUseScope(request.getUseScope());
        customer.setCreditLimit(request.getCreditLimit());
        customer.setEmail(trimToNull(request.getEmail()));
        customer.setContactName(StringUtils.hasText(request.getContactName())
                ? request.getContactName().trim() : request.getCustomerName().trim());
        customer.setContactPhone(request.getContactPhone().trim());
        customer.setAddress(trimToNull(request.getAddress()));
        int monthly = request.getMonthlyAllowed() == null ? 0 : request.getMonthlyAllowed();
        customer.setMonthlyAllowed(monthly);
        customer.setMonthlyPeriod(monthly == 1 ? request.getMonthlyPeriod() : null);
        int signed = request.getSigned() == null ? 0 : request.getSigned();
        customer.setSigned(signed);
        customer.setSignTime(signed == 1 ? request.getSignTime() : null);
        customer.setContractValidFrom(signed == 1 ? request.getContractValidFrom() : null);
        customer.setContractValidTo(signed == 1 ? request.getContractValidTo() : null);
        customer.setRemark(trimToNull(request.getRemark()));
    }

    private void validate(CustomerSaveRequest request, Long deptId) {
        List<String> errors = new ArrayList<>();
        if (request.getCustomerNature() == null
                || (request.getCustomerNature() != NATURE_PERSONAL && request.getCustomerNature() != NATURE_ENTERPRISE)) {
            errors.add("客户性质不合法");
        }
        if (request.getCustomerType() == null || request.getCustomerType() < 1 || request.getCustomerType() > 4) {
            errors.add("客户类型不合法");
        }
        if (request.getMemberLevel() == null || request.getMemberLevel() < 0 || request.getMemberLevel() > 3) {
            errors.add("会员等级不合法");
        }
        if (request.getCustomerNature() != null && request.getCustomerNature() == NATURE_ENTERPRISE
                && !StringUtils.hasText(request.getCompanyName())) {
            errors.add("企业客户必须填写公司名称");
        }
        if (request.getCustomerNature() != null && request.getCustomerNature() == NATURE_ENTERPRISE
                && !StringUtils.hasText(request.getContactName())) {
            errors.add("企业客户必须填写客户联系人");
        }
        if (request.getUseScope() == null || request.getUseScope() < 1 || request.getUseScope() > 4) {
            errors.add("使用范围不合法");
        }
        if (request.getUseScope() != null && request.getUseScope() == USE_SCOPE_SPECIFIED
                && (request.getUseDeptIds() == null || request.getUseDeptIds().isEmpty())) {
            errors.add("使用范围为指定机构时，请至少选择一个机构");
        }
        if (request.getCreditLimit() != null && request.getCreditLimit().compareTo(BigDecimal.ZERO) < 0) {
            errors.add("授信金额不能小于0");
        }
        if (request.getSenders() == null || request.getSenders().isEmpty()) {
            errors.add("请至少维护一个发货人");
        } else {
            for (int i = 0; i < request.getSenders().size(); i++) {
                CustomerSaveRequest.SenderItem item = request.getSenders().get(i);
                if (item == null || !StringUtils.hasText(item.getSenderName())) {
                    errors.add("第" + (i + 1) + "个发货人姓名不能为空");
                }
                if (item == null || !StringUtils.hasText(item.getSenderPhone())) {
                    errors.add("第" + (i + 1) + "个发货人电话不能为空");
                }
            }
        }
        if (request.getMonthlyAllowed() != null && request.getMonthlyAllowed() == 1
                && request.getMonthlyPeriod() == null) {
            errors.add("允许月结时必须选择月结账期");
        }
        if (request.getSigned() != null && request.getSigned() == 1 && request.getSignTime() == null) {
            errors.add("已签约时必须填写签约时间");
        }
        if (request.getContractValidFrom() != null && request.getContractValidTo() != null
                && request.getContractValidTo().isBefore(request.getContractValidFrom())) {
            errors.add("合同有效期止不能早于有效期起");
        }
        Set<String> routeKeys = new HashSet<>();
        if (request.getSalespersons() != null) {
            for (CustomerSaveRequest.SalespersonItem item : request.getSalespersons()) {
                if (item == null || item.getSalespersonId() == null) {
                    errors.add("业务员绑定不能为空");
                    continue;
                }
                boolean scopeEmpty = item.getRouteScope() == null;
                boolean routeEmpty = item.getRouteId() == null;
                if (scopeEmpty != routeEmpty) {
                    errors.add("业务员绑定的线路域和线路必须同时选择或同时留空");
                    continue;
                }
                if (!scopeEmpty && item.getRouteScope() != 1 && item.getRouteScope() != 2) {
                    errors.add("业务员绑定的线路域不合法");
                }
                String key = scopeEmpty ? "0:0" : item.getRouteScope() + ":" + item.getRouteId();
                if (!routeKeys.add(key)) {
                    errors.add("同一客户同一线路只能绑定一个业务员");
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new BizException(String.join("；", errors));
        }
        if (deptId == null) {
            throw new BizException("客户归属组织不能为空");
        }
    }

    private Long resolveDept(Long requested, UserOrgService.UserOrg org) {
        Long deptId = requested == null ? org.deptId() : requested;
        if (!userOrgService.manageDeptIds(org).contains(deptId)) {
            throw new BizException(403, "无权将客户归属到该机构");
        }
        SysDept dept = deptMapper.selectById(deptId);
        if (dept == null || !Boolean.TRUE.equals(dept.getStatus())) {
            throw new BizException("客户归属机构不存在或已停用");
        }
        return deptId;
    }

    /** 客户唯一性只认电话（编码另由数据库唯一约束）；同名不同电话允许并存 */
    private void checkPhoneUnique(String phone, Long excludeId) {
        Long samePhone = customerMapper.selectCount(Wrappers.<BizCustomer>lambdaQuery()
                .eq(BizCustomer::getContactPhone, phone)
                .ne(excludeId != null, BizCustomer::getId, excludeId));
        if (samePhone != null && samePhone > 0) {
            throw new BizException("客户电话已存在：" + phone);
        }
    }

    private void replaceSenders(Long customerId, Long deptId, List<CustomerSaveRequest.SenderItem> senders,
                                Long userId) {
        senderMapper.delete(Wrappers.<BizCustomerSender>lambdaQuery()
                .eq(BizCustomerSender::getCustomerId, customerId));
        List<CustomerSaveRequest.SenderItem> items = senders == null ? List.of() : senders;
        boolean hasDefault = items.stream().anyMatch(item -> item != null && Integer.valueOf(1).equals(item.getIsDefault()));
        for (int i = 0; i < items.size(); i++) {
            CustomerSaveRequest.SenderItem item = items.get(i);
            if (item == null) {
                continue;
            }
            int isDefault = hasDefault ? (Integer.valueOf(1).equals(item.getIsDefault()) ? 1 : 0)
                    : (i == 0 ? 1 : 0);
            insertSender(customerId, deptId, item.getSenderName().trim(), item.getSenderPhone().trim(),
                    isDefault, item.getSortOrder() == null ? i : item.getSortOrder(), userId);
        }
    }

    private void insertSender(Long customerId, Long deptId, String name, String phone,
                              int isDefault, int sortOrder, Long userId) {
        BizCustomerSender sender = new BizCustomerSender();
        sender.setCustomerId(customerId);
        sender.setSenderName(name);
        sender.setSenderPhone(phone);
        sender.setIsDefault(isDefault);
        sender.setSortOrder(sortOrder);
        sender.setStatus(1);
        sender.setDeptId(deptId);
        sender.setCreateBy(userId);
        sender.setCreateTime(LocalDateTime.now());
        sender.setUpdateBy(userId);
        senderMapper.insert(sender);
    }

    private boolean senderPhoneExists(Long customerId, String phone) {
        Long count = senderMapper.selectCount(Wrappers.<BizCustomerSender>lambdaQuery()
                .eq(BizCustomerSender::getCustomerId, customerId)
                .eq(BizCustomerSender::getSenderPhone, phone));
        return count != null && count > 0;
    }

    private void ensureSender(BizCustomer customer, String name, String phone, DataScopeContext context) {
        Long exists = senderMapper.selectCount(Wrappers.<BizCustomerSender>lambdaQuery()
                .eq(BizCustomerSender::getCustomerId, customer.getId())
                .eq(BizCustomerSender::getSenderName, name)
                .eq(BizCustomerSender::getSenderPhone, phone));
        if (exists == null || exists == 0) {
            insertSender(customer.getId(), customer.getDeptId(), name, phone, 0, 0, context.getUserId());
        }
    }

    private void replaceUseDepts(Long customerId, CustomerSaveRequest request) {
        useDeptMapper.delete(Wrappers.<BizCustomerUseDept>lambdaQuery()
                .eq(BizCustomerUseDept::getCustomerId, customerId));
        if (request.getUseScope() == null || request.getUseScope() != USE_SCOPE_SPECIFIED
                || request.getUseDeptIds() == null) {
            return;
        }
        DataScopeContext context = scopeService.requireLogin();
        for (Long deptId : new LinkedHashSet<>(request.getUseDeptIds())) {
            if (deptId == null) {
                continue;
            }
            BizCustomerUseDept row = new BizCustomerUseDept();
            row.setCustomerId(customerId);
            row.setDeptId(deptId);
            row.setCreateBy(context.getUserId());
            row.setCreateTime(LocalDateTime.now());
            useDeptMapper.insert(row);
        }
    }

    private void replaceSalespersons(Long customerId, Long deptId,
                                     List<CustomerSaveRequest.SalespersonItem> items, Long userId) {
        customerSalespersonMapper.delete(Wrappers.<BizCustomerSalesperson>lambdaQuery()
                .eq(BizCustomerSalesperson::getCustomerId, customerId));
        if (items == null) {
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            CustomerSaveRequest.SalespersonItem item = items.get(i);
            if (item == null || item.getSalespersonId() == null) {
                continue;
            }
            BizSalesperson salesperson = salespersonMapper.selectById(item.getSalespersonId());
            if (salesperson == null) {
                throw new BizException("业务员不存在：" + item.getSalespersonId());
            }
            BizCustomerSalesperson row = new BizCustomerSalesperson();
            row.setCustomerId(customerId);
            row.setSalespersonId(item.getSalespersonId());
            row.setRouteScope(item.getRouteScope());
            row.setRouteId(item.getRouteId());
            row.setSortOrder(item.getSortOrder() == null ? i : item.getSortOrder());
            row.setStatus(1);
            row.setDeptId(deptId);
            row.setCreateBy(userId);
            row.setCreateTime(LocalDateTime.now());
            row.setUpdateBy(userId);
            customerSalespersonMapper.insert(row);
        }
    }

    private BizCustomer requireView(Long id) {
        BizCustomer customer = id == null ? null : customerMapper.selectById(id);
        if (customer == null) {
            throw new BizException(404, "客户不存在或已删除");
        }
        DataScopeContext context = scopeService.requireLogin();
        if (!scopeService.canView(customer, context)) {
            throw new BizException(403, "无权访问该客户");
        }
        return customer;
    }

    private BizCustomer requireManage(Long id) {
        BizCustomer customer = id == null ? null : customerMapper.selectById(id);
        if (customer == null) {
            throw new BizException(404, "客户不存在或已删除");
        }
        if (!scopeService.canManage(customer.getDeptId())) {
            throw new BizException(403, "无权维护该客户");
        }
        return customer;
    }

    private CustomerVO toVO(BizCustomer customer, boolean detail) {
        CustomerVO vo = new CustomerVO();
        vo.setId(customer.getId());
        vo.setCustomerCode(customer.getCustomerCode());
        vo.setCustomerName(customer.getCustomerName());
        vo.setCustomerNature(customer.getCustomerNature());
        vo.setCustomerType(customer.getCustomerType());
        vo.setMemberLevel(customer.getMemberLevel());
        vo.setCompanyName(customer.getCompanyName());
        vo.setDeptId(customer.getDeptId());
        Map<Long, SysDept> depts = userOrgService.deptMap();
        SysDept dept = depts.get(customer.getDeptId());
        vo.setDeptName(dept == null ? null : dept.getDeptName());
        vo.setUseScope(customer.getUseScope());
        vo.setCreditLimit(customer.getCreditLimit());
        CustomerCreditVO credit = creditService.credit(customer);
        vo.setCreditUsed(credit.getUsed());
        vo.setCreditRemaining(credit.getRemaining());
        vo.setEmail(customer.getEmail());
        vo.setContactName(customer.getContactName());
        vo.setContactPhone(customer.getContactPhone());
        vo.setAddress(customer.getAddress());
        vo.setMonthlyAllowed(customer.getMonthlyAllowed());
        vo.setMonthlyPeriod(customer.getMonthlyPeriod());
        vo.setSigned(customer.getSigned());
        vo.setSignTime(customer.getSignTime());
        vo.setContractValidFrom(customer.getContractValidFrom());
        vo.setContractValidTo(customer.getContractValidTo());
        vo.setStatus(customer.getStatus());
        vo.setRemark(customer.getRemark());
        vo.setCreateTime(customer.getCreateTime());
        vo.setUpdateTime(customer.getUpdateTime());

        List<BizCustomerSender> senders = senderMapper.selectList(Wrappers.<BizCustomerSender>lambdaQuery()
                .eq(BizCustomerSender::getCustomerId, customer.getId())
                .orderByDesc(BizCustomerSender::getIsDefault)
                .orderByAsc(BizCustomerSender::getSortOrder)
                .orderByAsc(BizCustomerSender::getId));
        if (!senders.isEmpty()) {
            vo.setPrimarySenderName(senders.get(0).getSenderName());
            vo.setPrimarySenderPhone(senders.get(0).getSenderPhone());
        }
        if (!detail) {
            return vo;
        }
        vo.setSenders(senders.stream().map(this::toSenderVO).toList());
        vo.setUseDeptIds(new ArrayList<>(scopeService.useDeptIds(customer.getId())));
        vo.setSalespersons(salespersonVOs(customer.getId()));
        vo.setContracts(contractFileMapper.selectList(Wrappers.<BizCustomerContractFile>lambdaQuery()
                        .eq(BizCustomerContractFile::getCustomerId, customer.getId())
                        .orderByDesc(BizCustomerContractFile::getId))
                .stream().map(this::toContractVO).toList());
        return vo;
    }

    private List<CustomerSalespersonVO> salespersonVOs(Long customerId) {
        List<BizCustomerSalesperson> rows = customerSalespersonMapper.selectList(
                Wrappers.<BizCustomerSalesperson>lambdaQuery()
                        .eq(BizCustomerSalesperson::getCustomerId, customerId)
                        .orderByAsc(BizCustomerSalesperson::getSortOrder)
                        .orderByAsc(BizCustomerSalesperson::getId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = new HashSet<>();
        rows.forEach(row -> ids.add(row.getSalespersonId()));
        Map<Long, BizSalesperson> salesMap = new HashMap<>();
        if (!ids.isEmpty()) {
            salespersonMapper.selectBatchIds(ids).forEach(item -> salesMap.put(item.getId(), item));
        }
        Map<String, String> routeNames = routeNameMap();
        List<CustomerSalespersonVO> result = new ArrayList<>();
        for (BizCustomerSalesperson row : rows) {
            CustomerSalespersonVO vo = new CustomerSalespersonVO();
            vo.setId(row.getId());
            vo.setSalespersonId(row.getSalespersonId());
            BizSalesperson salesperson = salesMap.get(row.getSalespersonId());
            vo.setSalespersonName(salesperson == null ? null : salesperson.getSalespersonName());
            vo.setPhone(salesperson == null ? null : salesperson.getPhone());
            vo.setRouteScope(row.getRouteScope());
            vo.setRouteId(row.getRouteId());
            if (row.getRouteScope() != null && row.getRouteId() != null) {
                vo.setRouteName(routeNames.get(row.getRouteScope() + ":" + row.getRouteId()));
            } else {
                vo.setRouteName("不限线路");
            }
            vo.setSortOrder(row.getSortOrder());
            vo.setStatus(row.getStatus());
            result.add(vo);
        }
        return result;
    }

    private Map<String, String> routeNameMap() {
        Map<String, String> result = new HashMap<>();
        routeMapper.selectList(Wrappers.<SysRoute>lambdaQuery()).forEach(item ->
                result.put("1:" + item.getId(), item.getRouteName()));
        routeTransferMapper.selectList(Wrappers.<SysRouteTransfer>lambdaQuery()).forEach(item ->
                result.put("2:" + item.getId(), item.getRouteName()));
        return result;
    }

    private CustomerSenderVO toSenderVO(BizCustomerSender sender) {
        CustomerSenderVO vo = new CustomerSenderVO();
        vo.setId(sender.getId());
        vo.setSenderName(sender.getSenderName());
        vo.setSenderPhone(sender.getSenderPhone());
        vo.setIsDefault(sender.getIsDefault());
        vo.setSortOrder(sender.getSortOrder());
        return vo;
    }

    private CustomerContractVO toContractVO(BizCustomerContractFile file) {
        CustomerContractVO vo = new CustomerContractVO();
        vo.setId(file.getId());
        vo.setOriginalName(file.getOriginalName());
        vo.setContentType(file.getContentType());
        vo.setFileSize(file.getFileSize());
        vo.setCreateTime(file.getCreateTime());
        return vo;
    }

    private RouteOptionVO routeOption(Integer scope, Long id, String code, String name) {
        RouteOptionVO vo = new RouteOptionVO();
        vo.setRouteScope(scope);
        vo.setRouteId(id);
        vo.setRouteCode(code);
        vo.setRouteName(name);
        return vo;
    }

    private Integer parseScope(String key) {
        if (!StringUtils.hasText(key)) {
            return null;
        }
        int index = key.indexOf(':');
        if (index <= 0) {
            return null;
        }
        try {
            return Integer.valueOf(key.substring(0, index));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Long parseRouteId(String key) {
        if (!StringUtils.hasText(key)) {
            return null;
        }
        int index = key.indexOf(':');
        if (index <= 0 || index == key.length() - 1) {
            return null;
        }
        try {
            return Long.valueOf(key.substring(index + 1));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
