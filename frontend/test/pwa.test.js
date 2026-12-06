import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'

const manifest = JSON.parse(readFileSync(new URL('../public/manifest.webmanifest', import.meta.url), 'utf8'))
const html = readFileSync(new URL('../index.html', import.meta.url), 'utf8')

test('PWA manifest exposes a standalone Very Nails app and standard install icons', () => {
  assert.equal(manifest.name, 'Very Nails by Veronica Montorselli')
  assert.equal(manifest.short_name, 'Very Nails')
  assert.equal(manifest.display, 'standalone')
  assert.equal(manifest.start_url, '/')
  assert.ok(manifest.icons.some(icon => icon.sizes === '192x192'))
  assert.ok(manifest.icons.some(icon => icon.sizes === '512x512'))
})

test('all PWA and Apple touch icons exist and match their declared dimensions', () => {
  for (const size of [180, 192, 512]) {
    const png = readFileSync(new URL(`../public/icon-${size}.png`, import.meta.url))
    assert.equal(png.toString('hex', 0, 8), '89504e470d0a1a0a')
    assert.equal(png.readUInt32BE(16), size)
    assert.equal(png.readUInt32BE(20), size)
  }
  assert.match(html, /rel="manifest" href="\/manifest\.webmanifest"/)
  assert.match(html, /rel="apple-touch-icon" sizes="180x180" href="\/icon-180\.png"/)
})
