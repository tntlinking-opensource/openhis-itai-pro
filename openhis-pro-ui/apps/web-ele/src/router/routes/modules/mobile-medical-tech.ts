import type { RouteRecordRaw } from 'vue-router';

/** 移动端医技执行静态路由（脱离 BasicLayout） */
const mobileMedicalTechRoutes: RouteRecordRaw[] = [
  {
    name: 'MobileMedicalTechQueue',
    path: '/m/medical-tech',
    component: () => import('#/views/mobile/medical-tech/index.vue'),
    meta: {
      hideInMenu: true,
      hideInTab: true,
      noBasicLayout: true,
      title: '医技执行',
    },
  },
  {
    name: 'MobileMedicalTechExecution',
    path: '/m/medical-tech/execution',
    component: () => import('#/views/mobile/medical-tech/execution.vue'),
    meta: {
      hideInMenu: true,
      hideInTab: true,
      noBasicLayout: true,
      title: '执行单',
    },
  },
];

export default mobileMedicalTechRoutes;
