<script setup>
// 分类胶囊行：「全部」+ facets 里的一级分类，其下若有子分类则紧随其后显示（api-spec §4.7.1、§4.14）。
import { useTaxonomy } from '@/stores/taxonomy'

defineProps({ active: { type: String, default: null } })
const taxonomy = useTaxonomy()
</script>

<template>
  <nav class="pills" aria-label="文章分类">
    <router-link to="/" class="pill" :class="{ on: !active }">全部</router-link>
    <template v-for="c in taxonomy.categories" :key="c.id">
      <router-link
        :to="{ name: 'blog-category', params: { id: String(c.id) } }"
        class="pill"
        :class="{ on: active === String(c.id) }"
      >{{ c.name }}</router-link>
      <router-link
        v-for="k in c.children ?? []"
        :key="k.id"
        :to="{ name: 'blog-category', params: { id: String(k.id) } }"
        class="pill sub"
        :class="{ on: active === String(k.id) }"
      >{{ k.name }}</router-link>
    </template>
  </nav>
</template>

<style scoped>
.pills { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 24px; }
.pill { border: 1px solid #e2dccf; background: #fff; color: var(--ink-2); border-radius: 999px; padding: 6px 16px; font-size: 14px; }
.pill:hover { border-color: var(--accent); color: var(--accent); }
.pill.on { background: var(--ink); color: var(--paper); border-color: var(--ink); }
.pill.sub { font-size: 13px; padding: 5px 13px; opacity: .9; }
</style>
