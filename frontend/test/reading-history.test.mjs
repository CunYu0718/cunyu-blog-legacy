import assert from 'node:assert/strict'
import test from 'node:test'
import { clearReadingHistory, getReadingHistory, saveReadingProgress } from '../src/utils/readingHistory.js'

function memoryStorage() {
  const values = new Map()
  return {
    getItem: (key) => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
    removeItem: (key) => values.delete(key)
  }
}

test('reading history is bounded, canonical and clearable', () => {
  const storage = memoryStorage()
  for (let index = 0; index < 8; index += 1) {
    saveReadingProgress({ path: `/posts/${index}`, title: `Post ${index}`, category: 'Notes' }, index * 20, storage)
  }
  saveReadingProgress({ path: '/posts/7', title: 'Updated title', category: '技术' }, 101, storage)

  const history = getReadingHistory(storage)
  assert.equal(history.length, 6)
  assert.deepEqual(history[0], {
    path: '/posts/7',
    title: 'Updated title',
    category: '技术',
    progress: 100,
    updatedAt: history[0].updatedAt
  })
  assert.equal(new Set(history.map((entry) => entry.path)).size, history.length)

  clearReadingHistory(storage)
  assert.deepEqual(getReadingHistory(storage), [])
})
