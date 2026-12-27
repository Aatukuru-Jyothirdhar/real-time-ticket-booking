// Run against a fresh local starter with "node scripts/race.mjs". No npm packages needed.
import assert from 'node:assert/strict'

const api = 'http://127.0.0.1:8080/api/shows/1'
const seatId = 'A1'

async function newSession() {
  const res = await fetch(api + '/seats')
  assert.equal(res.status, 200, 'Check that the starter is running on port 8080')
  const cookie = res.headers.get('set-cookie')?.split(';')[0]
  assert.ok(cookie, 'Expected a new browser session')
  const seat = (await res.json()).seats.find(s => s.id === seatId)
  assert.equal(seat.status, 'AVAILABLE', 'Release A1 in the demo before running this test')
  return cookie
}

function request(cookie, method) {
  const options = { method, headers: { cookie, 'Content-Type': 'application/json' } }
  if (method === 'POST') options.body = JSON.stringify({ seatIds: [seatId] })
  return fetch(api + (method === 'GET' ? '/seats' : '/hold'), options)
}

async function readSeat(cookie) {
  const response = await request(cookie, 'GET')
  assert.equal(response.status, 200)
  return (await response.json()).seats.find(seat => seat.id === seatId)
}

const sessions = await Promise.all([newSession(), newSession()])
assert.notEqual(sessions[0], sessions[1])

try {
  const results = await Promise.all(sessions.map(cookie => request(cookie, 'POST')))
  const codes = results.map(r => r.status)
  console.log('Two simultaneous requests for A1 returned', ...codes)
  assert.deepEqual([...codes].sort(), [201, 409])

  const winner = sessions[codes.indexOf(201)]
  const loser = sessions[codes.indexOf(409)]
  assert.equal((await readSeat(winner)).mine, true)
  assert.equal((await readSeat(loser)).mine, false)
  assert.equal((await request(loser, 'DELETE')).status, 200)
  assert.equal((await readSeat(winner)).status, 'HELD', 'Another session released the hold')
  assert.equal((await request(winner, 'DELETE')).status, 200)
  assert.equal((await readSeat(loser)).status, 'AVAILABLE')
  console.log('Passed. Exactly one winner, owner-only release, A1 available again.')
} finally {
  // Clean up these two test sessions even if an assertion fails.
  await Promise.allSettled(sessions.map(cookie => request(cookie, 'DELETE')))
}
