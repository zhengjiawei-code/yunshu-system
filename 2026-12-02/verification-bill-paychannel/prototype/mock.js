/* 演示数据：全部为贴近业务的真实样例，不是占位符。刷新页面即恢复初始数据。 */
window.MOCK = (function () {
  const ORGS = [
    { id: 1, name: '杭州转运中心', code: 'HZ' },
    { id: 2, name: '上海分拨中心', code: 'SH' },
    { id: 3, name: '南京江宁网点', code: 'NJ' }
  ];

  const FEE_NAMES = {
    INC01: '现付运费',
    INC02: '到付运费',
    INC03: '回付运费',
    INC04: '月结运费',
    FEE0010: '现付运输费',
    FEE0011: '回付运输费',
    FEE0012: '到站运输费',
    FEE0013: '现付油卡费',
    FEE0019: '到站卸车费',
    FEE0020: '到站其他费',
    FEE0022: '派送费',
    FEE0023: '外转费',
    FEE0024: '现返',
    FEE0025: '欠返',
    FEE0026: '派送其他费',
    FEE0027: '外转送货费',
    FEE0029: '代收款'
  };

  const FEE_CATEGORY = {
    INC01: 1, INC02: 1, INC03: 1, INC04: 1,
    FEE0010: 2, FEE0011: 2, FEE0012: 2, FEE0013: 2, FEE0019: 2, FEE0020: 2,
    FEE0022: 2, FEE0023: 2, FEE0024: 2, FEE0025: 2, FEE0026: 2, FEE0027: 2,
    FEE0029: 3
  };

  function fees(values) {
    const base = {
      INC01: 0, INC02: 0, INC03: 0, INC04: 0,
      FEE0010: 0, FEE0011: 0, FEE0012: 0, FEE0013: 0, FEE0019: 0, FEE0020: 0,
      FEE0022: 0, FEE0023: 0, FEE0024: 0, FEE0025: 0, FEE0026: 0, FEE0027: 0, FEE0029: 0
    };
    return Object.assign(base, values || {});
  }

  const WAYBILLS = [
    {
      id: 1, no: 'YS202612020001', customer: '杭州明辉商贸有限公司', status: '已签收', arriveTime: '2026-12-02 08:40',
      cargo: '服装百货', qty: 120, weight: 2.8, volume: 12.6, orgId: 1,
      route: '杭州 → 上海', driver: '王建国', plate: '浙A·7F216',
      fees: fees({ INC01: 3800, INC03: 2600, FEE0024: 300, FEE0025: 150, FEE0023: 1200, FEE0027: 300, FEE0022: 450, FEE0026: 80, FEE0029: 12800 })
    },
    {
      id: 2, no: 'YS202612020002', customer: '宁波恒达机械有限公司', status: '运输中', arriveTime: '2026-12-02 10:15',
      cargo: '机械配件', qty: 36, weight: 5.2, volume: 8.4, orgId: 1,
      route: '宁波 → 合肥', driver: '李海峰', plate: '浙B·3K902',
      fees: fees({ INC02: 4200, FEE0022: 600 })
    },
    {
      id: 3, no: 'YS202612020003', customer: '苏州华辰电子科技有限公司', status: '已到站', arriveTime: '2026-12-02 07:55',
      cargo: '电子元件', qty: 88, weight: 1.6, volume: 6.2, orgId: 1,
      route: '苏州 → 杭州', driver: '陈志强', plate: '苏E·2M881',
      fees: fees({ INC04: 8800, FEE0024: 800, FEE0025: 400, FEE0023: 900, FEE0026: 120 })
    },
    {
      id: 4, no: 'YS202612020004', customer: '义乌小商品城贸易有限公司', status: '已签收', arriveTime: '2026-12-01 18:20',
      cargo: '日用百货', qty: 240, weight: 3.4, volume: 15.8, orgId: 1,
      route: '义乌 → 无锡', driver: '赵德胜', plate: '浙G·8T315',
      fees: fees({ INC01: 1600, INC03: 3000, FEE0022: 380, FEE0029: 5600 })
    },
    {
      id: 5, no: 'YS202612020005', customer: '嘉兴嘉禾食品有限公司', status: '待配载', arriveTime: '2026-12-02 11:05',
      cargo: '食品饮料', qty: 160, weight: 4.1, volume: 9.6, orgId: 1,
      route: '嘉兴 → 南京', driver: '—', plate: '—',
      fees: fees({ INC01: 5200, FEE0024: 200, FEE0025: 100 })
    },
    {
      id: 6, no: 'YS202612020006', customer: '绍兴越达纺织有限公司', status: '运输中', arriveTime: '2026-12-02 09:30',
      cargo: '纺织面料', qty: 72, weight: 2.2, volume: 7.5, orgId: 1,
      route: '绍兴 → 上海', driver: '孙立平', plate: '浙D·6L708',
      fees: fees({ INC02: 3600, FEE0022: 450, FEE0026: 80 })
    },
    {
      id: 7, no: 'YS202612020007', customer: '湖州久盛木业有限公司', status: '已签收', arriveTime: '2026-12-01 16:10',
      cargo: '板材', qty: 48, weight: 6.8, volume: 10.2, orgId: 1,
      route: '湖州 → 苏州', driver: '周文斌', plate: '浙E·9H523',
      fees: fees({ INC04: 7400, FEE0023: 1200, FEE0024: 500, FEE0027: 300 })
    },
    {
      id: 8, no: 'YS202612020008', customer: '上海联创物流有限公司', status: '已签收', arriveTime: '2026-12-02 06:45',
      cargo: '快递集包', qty: 320, weight: 2.9, volume: 13.4, orgId: 2,
      route: '上海 → 杭州', driver: '吴国平', plate: '沪C·5R118',
      fees: fees({ INC01: 2600, INC02: 1800, FEE0029: 9600 })
    },
    {
      id: 9, no: 'YS202612020009', customer: '南京中通供应链管理有限公司', status: '已到站', arriveTime: '2026-12-02 12:20',
      cargo: '汽配', qty: 64, weight: 3.8, volume: 8.8, orgId: 2,
      route: '南京 → 杭州', driver: '徐建明', plate: '苏A·1P663',
      fees: fees({ INC03: 4200, FEE0022: 520, FEE0025: 260 })
    },
    {
      id: 10, no: 'YS202612020010', customer: '无锡新峰建材有限公司', status: '运输中', arriveTime: '2026-12-02 08:05',
      cargo: '建材', qty: 90, weight: 7.6, volume: 11.5, orgId: 3,
      route: '无锡 → 合肥', driver: '朱永康', plate: '苏B·4D907',
      fees: fees({ INC04: 9600, FEE0023: 1500, FEE0024: 600, FEE0027: 350 })
    },
    {
      id: 11, no: 'YS202612020011', customer: '常州瑞达化工有限公司', status: '已签收', arriveTime: '2026-12-01 14:35',
      cargo: '化工原料', qty: 40, weight: 4.5, volume: 6.0, orgId: 3,
      route: '常州 → 杭州', driver: '何志刚', plate: '苏D·7C330',
      fees: fees({ INC01: 3100, INC02: 2200 })
    },
    {
      id: 12, no: 'YS202612020012', customer: '合肥安泰电器有限公司', status: '待配载', arriveTime: '2026-12-02 13:10',
      cargo: '家用电器', qty: 110, weight: 5.6, volume: 14.2, orgId: 3,
      route: '合肥 → 上海', driver: '—', plate: '—',
      fees: fees({ INC03: 6800, FEE0022: 700, FEE0024: 350, FEE0026: 150 })
    },
    {
      id: 13, no: 'YS202612020013', customer: '杭州云栖家居有限公司', status: '已到站', arriveTime: '2026-12-02 09:50',
      cargo: '家居用品', qty: 58, weight: 3.1, volume: 9.9, orgId: 1,
      route: '杭州 → 南京', driver: '张伟民', plate: '浙A·2X771',
      fees: fees({ INC04: 5400, FEE0023: 800, FEE0025: 180 })
    },
    {
      id: 14, no: 'YS202612020014', customer: '宁波海辰水产有限公司', status: '已签收', arriveTime: '2026-12-01 11:25',
      cargo: '冷冻水产', qty: 200, weight: 6.0, volume: 10.5, orgId: 1,
      route: '宁波 → 杭州', driver: '罗成', plate: '浙B·8Q410',
      fees: fees({ INC01: 4600, INC02: 2900, FEE0029: 15800 })
    }
  ];

  const TRIPS = [
    {
      id: 1, no: 'CT20261202001', name: '杭州 → 上海干线', status: '已发车', orgId: 1,
      driver: '王建国', plate: '浙A·7F216', departTime: '2026-12-02 06:30',
      fees: { FEE0010: 6800, FEE0011: 3200, FEE0013: 1500 },
      dests: [
        { id: 1, subNo: 'CT20261202001-01', destName: '上海闵行网点', status: '已卸车', arriveTime: '2026-12-02 11:20', fees: { FEE0012: 1200, FEE0019: 600, FEE0020: 180 } },
        { id: 2, subNo: 'CT20261202001-02', destName: '上海浦东网点', status: '运输中', arriveTime: '2026-12-02 13:40', fees: { FEE0012: 900, FEE0019: 450, FEE0020: 120 } }
      ]
    },
    {
      id: 2, no: 'CT20261202002', name: '杭州 → 南京干线', status: '已到车', orgId: 1,
      driver: '李海峰', plate: '浙A·5K221', departTime: '2026-12-01 22:10',
      fees: { FEE0010: 5200, FEE0011: 2400, FEE0013: 900 },
      dests: [
        { id: 1, subNo: 'CT20261202002-01', destName: '南京江宁网点', status: '已卸车', arriveTime: '2026-12-02 07:10', fees: { FEE0012: 800, FEE0019: 380, FEE0020: 90 } },
        { id: 2, subNo: 'CT20261202002-02', destName: '南京六合网点', status: '已到车', arriveTime: '2026-12-02 08:05', fees: { FEE0012: 600, FEE0019: 260, FEE0020: 70 } }
      ]
    },
    {
      id: 3, no: 'CT20261202003', name: '宁波 → 合肥干线', status: '已发车', orgId: 2,
      driver: '陈志强', plate: '浙B·3K902', departTime: '2026-12-02 05:50',
      fees: { FEE0010: 7600, FEE0011: 3000, FEE0013: 1800 },
      dests: [
        { id: 1, subNo: 'CT20261202003-01', destName: '合肥蜀山网点', status: '运输中', arriveTime: '2026-12-02 14:30', fees: { FEE0012: 1400, FEE0019: 700, FEE0020: 160 } },
        { id: 2, subNo: 'CT20261202003-02', destName: '合肥包河网点', status: '运输中', arriveTime: '2026-12-02 15:10', fees: { FEE0012: 1100, FEE0019: 520, FEE0020: 130 } }
      ]
    },
    {
      id: 4, no: 'CT20261202004', name: '义乌 → 无锡支线', status: '已到车', orgId: 1,
      driver: '赵德胜', plate: '浙G·8T315', departTime: '2026-12-01 19:20',
      fees: { FEE0010: 4800, FEE0011: 1800, FEE0013: 1200 },
      dests: [
        { id: 1, subNo: 'CT20261202004-01', destName: '无锡梁溪网点', status: '已卸车', arriveTime: '2026-12-02 06:40', fees: { FEE0012: 700, FEE0019: 320, FEE0020: 80 } },
        { id: 2, subNo: 'CT20261202004-02', destName: '无锡新吴网点', status: '已卸车', arriveTime: '2026-12-02 07:25', fees: { FEE0012: 650, FEE0019: 300, FEE0020: 75 } }
      ]
    },
    {
      id: 5, no: 'CT20261202005', name: '杭州 → 苏州支线', status: '待发车', orgId: 3,
      driver: '孙立平', plate: '苏E·2M881', departTime: '2026-12-02 18:00',
      fees: { FEE0010: 3900, FEE0011: 1500, FEE0013: 800 },
      dests: [
        { id: 1, subNo: 'CT20261202005-01', destName: '苏州工业园网点', status: '待卸车', arriveTime: '2026-12-02 21:30', fees: { FEE0012: 600, FEE0019: 280, FEE0020: 60 } },
        { id: 2, subNo: 'CT20261202005-02', destName: '苏州吴中网点', status: '待卸车', arriveTime: '2026-12-02 22:10', fees: { FEE0012: 550, FEE0019: 240, FEE0020: 50 } }
      ]
    }
  ];

  const PAY_CHANNELS = [
    {
      id: 1, name: '杭州工行对公账户', type: 3, usage: 3,
      accountName: '杭州云枢物流有限公司', bankName: '中国工商银行杭州高新支行',
      accountNo: '1202 0001 0900 1234 567', orgId: 1, status: 1, remark: '核销收付款主账户'
    },
    {
      id: 2, name: '杭州微信收款', type: 1, usage: 1,
      accountName: '杭州云枢物流有限公司', bankName: '', accountNo: 'HZ-WX-2026',
      orgId: 1, status: 1, remark: '门店收款码'
    },
    {
      id: 3, name: '杭州支付宝收款', type: 2, usage: 3,
      accountName: '杭州云枢物流有限公司', bankName: '', accountNo: 'HZ-ALI-8899',
      orgId: 1, status: 1, remark: ''
    },
    {
      id: 4, name: '杭州现金备用金', type: 5, usage: 3,
      accountName: '财务部现金备用金', bankName: '', accountNo: '',
      orgId: 1, status: 1, remark: '仅用于小额到付/代收'
    },
    {
      id: 5, name: '上海建行对公账户', type: 3, usage: 3,
      accountName: '上海云枢分拨有限公司', bankName: '中国建设银行上海浦东分行',
      accountNo: '3100 1500 9000 8888', orgId: 2, status: 1, remark: '分拨中心主账户'
    },
    {
      id: 6, name: '南京农行付款户', type: 3, usage: 2,
      accountName: '南京云枢江宁网点', bankName: '中国农业银行南京江宁支行',
      accountNo: '1030 5000 1234 5678', orgId: 3, status: 0, remark: '暂停使用，待年检更新'
    },
    {
      id: 7, name: '合肥微信收款', type: 1, usage: 1,
      accountName: '合肥云枢网点', bankName: '', accountNo: 'HEFEI-WX-01',
      orgId: 3, status: 1, remark: ''
    }
  ];

  function op(action, operator, time, remark, amount) {
    return { action, operator, time, remark: remark || '', amount: amount || 0 };
  }

  function bill(cfg) {
    const signed = cfg.items.reduce(function (sum, item) {
      return sum + Number(item.actualAmount || 0) * (item.sign === -1 ? -1 : 1);
    }, 0);
    return Object.assign({
      id: cfg.id,
      billNo: cfg.billNo,
      orgId: cfg.orgId || 1,
      billType: cfg.billType || 1,
      businessType: cfg.businessType,
      direction: cfg.direction || (signed >= 0 ? 1 : 2),
      totalAmount: cfg.totalAmount != null ? cfg.totalAmount : Math.abs(signed),
      netAmount: cfg.netAmount != null ? cfg.netAmount : signed,
      grossReceivable: cfg.grossReceivable || 0,
      grossPayable: cfg.grossPayable || 0,
      periodStart: cfg.periodStart || '',
      periodEnd: cfg.periodEnd || '',
      counterparty: cfg.counterparty || '',
      counterpartyPhone: cfg.counterpartyPhone || '0571-8822 6100',
      agentName: cfg.agentName || '家伟',
      summary: cfg.summary || '',
      auditStatus: cfg.auditStatus || 0,
      settleStatus: cfg.settleStatus || 0,
      payChannelId: cfg.payChannelId || 1,
      verifyBy: cfg.verifyBy || '家伟',
      verifyTime: cfg.verifyTime || '2026-12-02 09:00',
      auditBy: cfg.auditBy || '',
      auditTime: cfg.auditTime || '',
      auditRemark: cfg.auditRemark || '',
      settleNo: cfg.settleNo || '',
      settleBy: cfg.settleBy || '',
      settleTime: cfg.settleTime || '',
      settleRemark: cfg.settleRemark || '',
      cancelSettleReason: cfg.cancelSettleReason || '',
      deleted: 0,
      items: cfg.items,
      oplogs: cfg.oplogs || []
    }, cfg.extra || {});
  }

  const BILLS = [
    bill({
      id: 1, billNo: 'SOA202612020001', businessType: 1, direction: 1, payChannelId: 1,
      counterparty: '杭州明辉商贸有限公司', summary: '12月2日现付/到付运费核销',
      verifyTime: '2026-12-02 09:12', auditStatus: 0, settleStatus: 0,
      items: [
        { feeKey: 'wb:1:INC01', feeCode: 'INC01', feeName: '现付运费', sign: 1, actualAmount: 3000 },
        { feeKey: 'wb:2:INC02', feeCode: 'INC02', feeName: '到付运费', sign: 1, actualAmount: 4200 }
      ],
      oplogs: [op(1, '家伟', '2026-12-02 09:12', '发起核销，生成账单', 7200)]
    }),
    bill({
      id: 2, billNo: 'SOA202612020002', billType: 2, businessType: 3, direction: 2, payChannelId: 1,
      counterparty: '杭州顺达运输有限公司', summary: '12月2日杭州—上海干线运输费',
      verifyTime: '2026-12-02 09:40', auditStatus: 1, settleStatus: 0,
      auditBy: '周敏', auditTime: '2026-12-02 10:05',
      items: [
        { feeKey: 'trip:1:FEE0010', feeCode: 'FEE0010', feeName: '现付运输费', sign: 1, actualAmount: 5000 },
        { feeKey: 'trip:1:FEE0013', feeCode: 'FEE0013', feeName: '现付油卡费', sign: 1, actualAmount: 1200 }
      ],
      oplogs: [
        op(1, '家伟', '2026-12-02 09:40', '发起核销，生成账单', 6200),
        op(2, '周敏', '2026-12-02 10:05', '审核通过', 6200)
      ]
    }),
    bill({
      id: 3, billNo: 'SOA202612020003', businessType: 2, direction: 2, payChannelId: 1,
      counterparty: '苏州华辰电子科技有限公司', summary: '11月返款结算（现返+欠返）',
      verifyTime: '2026-12-01 16:20', auditStatus: 1, settleStatus: 1,
      auditBy: '周敏', auditTime: '2026-12-01 17:00',
      settleNo: 'RAB202612010001', settleBy: '家伟', settleTime: '2026-12-01 17:30',
      settleRemark: '网银转账，流水号 20261201173001',
      items: [
        { feeKey: 'wb:3:FEE0024', feeCode: 'FEE0024', feeName: '现返', sign: 1, actualAmount: 800 },
        { feeKey: 'wb:3:FEE0025', feeCode: 'FEE0025', feeName: '欠返', sign: 1, actualAmount: 400 }
      ],
      oplogs: [
        op(1, '家伟', '2026-12-01 16:20', '发起核销，生成账单', 1200),
        op(2, '周敏', '2026-12-01 17:00', '审核通过', 1200),
        op(5, '家伟', '2026-12-01 17:30', '结算完成，网银转账', 1200)
      ]
    }),
    bill({
      id: 4, billNo: 'SOA202612020004', billType: 2, businessType: 4, direction: 2, payChannelId: 1,
      counterparty: '上海闵行网点', summary: '12月1日上海线路落货费',
      verifyTime: '2026-12-01 15:10', auditStatus: 2, settleStatus: 0,
      auditBy: '周敏', auditTime: '2026-12-01 15:45', auditRemark: '到站卸车费单价与协议不一致，请复核后再提交。',
      items: [
        { feeKey: 'dest:1:1:FEE0012', feeCode: 'FEE0012', feeName: '到站运输费', sign: 1, actualAmount: 1200 },
        { feeKey: 'dest:1:1:FEE0019', feeCode: 'FEE0019', feeName: '到站卸车费', sign: 1, actualAmount: 600 }
      ],
      oplogs: [
        op(1, '家伟', '2026-12-01 15:10', '发起核销，生成账单', 1800),
        op(3, '周敏', '2026-12-01 15:45', '驳回：到站卸车费单价与协议不一致', 1800)
      ]
    }),
    bill({
      id: 5, billNo: 'SOA202612020005', businessType: 7, direction: 1, payChannelId: 1,
      counterparty: '杭州明辉商贸有限公司', summary: '12月2日代收款转付',
      verifyTime: '2026-12-02 09:55', auditStatus: 0, settleStatus: 0,
      items: [
        { feeKey: 'wb:1:FEE0029', feeCode: 'FEE0029', feeName: '代收款', sign: 1, actualAmount: 12800 }
      ],
      oplogs: [op(1, '家伟', '2026-12-02 09:55', '发起核销，生成账单', 12800)]
    }),
    bill({
      id: 6, billNo: 'SOA202612020006', businessType: 6, direction: 2, payChannelId: 1,
      counterparty: '绍兴越达纺织有限公司', summary: '11月派送费月结',
      verifyTime: '2026-12-01 14:05', auditStatus: 1, settleStatus: 0,
      auditBy: '周敏', auditTime: '2026-12-01 14:40',
      items: [
        { feeKey: 'wb:6:FEE0022', feeCode: 'FEE0022', feeName: '派送费', sign: 1, actualAmount: 450 },
        { feeKey: 'wb:6:FEE0026', feeCode: 'FEE0026', feeName: '派送其他费', sign: 1, actualAmount: 80 }
      ],
      oplogs: [
        op(1, '家伟', '2026-12-01 14:05', '发起核销，生成账单', 530),
        op(2, '周敏', '2026-12-01 14:40', '审核通过', 530)
      ]
    }),
    bill({
      id: 7, billNo: 'SOA202612020007', businessType: 5, direction: 2, payChannelId: 1,
      counterparty: '湖州久盛木业有限公司', summary: '外转费及外转送货费结算',
      verifyTime: '2026-12-01 11:20', auditStatus: 1, settleStatus: 1,
      auditBy: '周敏', auditTime: '2026-12-01 11:50',
      settleNo: 'RAB202612010002', settleBy: '家伟', settleTime: '2026-12-01 13:10',
      settleRemark: '已通过工行对公账户付款',
      items: [
        { feeKey: 'wb:7:FEE0023', feeCode: 'FEE0023', feeName: '外转费', sign: 1, actualAmount: 1200 },
        { feeKey: 'wb:7:FEE0027', feeCode: 'FEE0027', feeName: '外转送货费', sign: 1, actualAmount: 300 }
      ],
      oplogs: [
        op(1, '家伟', '2026-12-01 11:20', '发起核销，生成账单', 1500),
        op(2, '周敏', '2026-12-01 11:50', '审核通过', 1500),
        op(5, '家伟', '2026-12-01 13:10', '结算完成，工行对公付款', 1500)
      ]
    }),
    bill({
      id: 8, billNo: 'SOA202612020008', billType: 4, businessType: 8, direction: 1, payChannelId: 1,
      counterparty: '杭州顺达运输有限公司', summary: '11月承运商往来对账（预留展示）',
      verifyTime: '2026-12-02 10:20', auditStatus: 0, settleStatus: 0,
      grossReceivable: 9600, grossPayable: 7950, netAmount: 1650, totalAmount: 1650,
      periodStart: '2026-11-01', periodEnd: '2026-11-30',
      items: [
        { feeKey: 'recon:2611:cod', feeCode: 'FEE0029', feeName: '代收款', sign: 1, actualAmount: 9600, feeAmount: 9600, sourceNo: '11月承运商对账汇总', customer: '杭州顺达运输有限公司' },
        { feeKey: 'recon:2611:transport', feeCode: 'FEE0010', feeName: '现付运输费', sign: -1, actualAmount: 5200, feeAmount: 5200, sourceNo: '11月承运商对账汇总', customer: '杭州顺达运输有限公司' },
        { feeKey: 'recon:2611:oil', feeCode: 'FEE0013', feeName: '现付油卡费', sign: -1, actualAmount: 900, feeAmount: 900, sourceNo: '11月承运商对账汇总', customer: '杭州顺达运输有限公司' },
        { feeKey: 'recon:2611:transfer', feeCode: 'FEE0023', feeName: '外转费', sign: -1, actualAmount: 1500, feeAmount: 1500, sourceNo: '11月承运商对账汇总', customer: '杭州顺达运输有限公司' },
        { feeKey: 'recon:2611:transfer-extra', feeCode: 'FEE0027', feeName: '外转送货费', sign: -1, actualAmount: 350, feeAmount: 350, sourceNo: '11月承运商对账汇总', customer: '杭州顺达运输有限公司' }
      ],
      oplogs: [op(1, '家伟', '2026-12-02 10:20', '承运商对账结果进入账单中心（预留展示）', 1650)]
    })
  ];

  return {
    ORGS: ORGS,
    FEE_NAMES: FEE_NAMES,
    FEE_CATEGORY: FEE_CATEGORY,
    WAYBILLS: WAYBILLS,
    TRIPS: TRIPS,
    PAY_CHANNELS: PAY_CHANNELS,
    BILLS: BILLS,
    BILL_SEQ_START: 8,
    SETTLE_SEQ_START: 2
  };
})();
