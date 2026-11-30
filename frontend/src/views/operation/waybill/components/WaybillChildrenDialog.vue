<template>
  <el-dialog
    :model-value="visible"
    :title="`子单清单 · ${parentNo}`"
    width="900px"
    @update:model-value="emit('update:visible', $event)"
  >
    <waybill-children-panel
      v-if="visible"
      :waybill-id="waybillId"
      :table-height="380"
      @loaded="parentNo = $event"
    />
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import WaybillChildrenPanel from './WaybillChildrenPanel.vue'

defineProps<{
  visible: boolean
  waybillId?: number
}>()

const emit = defineEmits<{ 'update:visible': [value: boolean] }>()

const parentNo = ref('')
</script>
