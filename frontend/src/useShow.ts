import { useCallback, useEffect, useRef, useState } from 'react'

export type Seat = {
  id: string
  priceCents: number
  status: 'AVAILABLE' | 'HELD' | 'BOOKED'
  mine: boolean
  expiresAt: number | null
}

type Snapshot = { showId: number; serverTime: number; seats: Seat[] }
const api = '/api/shows/1'

export function useShow() {
  const [seats, setSeats] = useState<Seat[]>([])
  const [online, setOnline] = useState(false)
  const [failed, setFailed] = useState(false)
  const [pending, setPending] = useState(false)
  const [notice, setNotice] = useState('')
  const [selected, setSelected] = useState<string[]>([])
  const [deadline, setDeadline] = useState<number | null>(null)
  const [seconds, setSeconds] = useState(0)
  const request = useRef(0)
  const writing = useRef(false)

  const apply = useCallback((snapshot: Snapshot) => {
    setSeats(snapshot.seats)
    setFailed(false)
    // The server decides when the hold ends, even if the browser clock is off.
    const expiry = snapshot.seats.find(seat => seat.mine)?.expiresAt
    const remaining = expiry ? Math.max(0, expiry - snapshot.serverTime) : 0
    setDeadline(expiry ? Date.now() + remaining : null)
    setSeconds(Math.ceil(remaining / 1000))
  }, [])

  const refresh = useCallback(async () => {
    if (writing.current) return
    const id = ++request.current
    try {
      const response = await fetch(api + '/seats', { cache: 'no-store' })
      if (!response.ok) throw new Error()
      const snapshot: Snapshot = await response.json()
      // Ignore slower reads that finish after a newer read or a mutation.
      if (id === request.current) apply(snapshot)
    } catch {
      if (id === request.current) setFailed(true)
    }
  }, [apply])

  useEffect(() => {
    void refresh()
    let stream: EventSource
    let retry: number | undefined
    function connect() {
      stream = new EventSource(api + '/events')
      stream.onopen = () => {
        setOnline(true)
        void refresh() // Also reconciles changes missed during a disconnect.
      }
      stream.onerror = () => {
        setOnline(false)
        // EventSource retries network drops, but a proxy error can close it permanently.
        if (stream.readyState === EventSource.CLOSED) retry = window.setTimeout(connect, 4000)
      }
      stream.addEventListener('seats-changed', refresh)
    }
    connect()
    const backup = window.setInterval(refresh, 15_000)
    return () => {
      ++request.current
      stream.close()
      window.clearTimeout(retry)
      window.clearInterval(backup)
    }
  }, [refresh])

  useEffect(() => {
    if (!deadline) return
    const timer = window.setInterval(() => {
      const left = Math.ceil((deadline - Date.now()) / 1000)
      setSeconds(Math.max(0, left))
      if (left <= 0) {
        window.clearInterval(timer)
        void refresh()
      }
    }, 500)
    return () => window.clearInterval(timer)
  }, [deadline, refresh])

  const held = seats.filter(seat => seat.mine)
  const chosen = seats.filter(seat => selected.includes(seat.id) && seat.status === 'AVAILABLE')

  // A different browser may hold a selected seat before we submit the request.
  useEffect(() => {
    if (pending || !selected.length) return
    if (held.length) setSelected([])
    else if (chosen.length !== selected.length) {
      setSelected(chosen.map(seat => seat.id))
      setNotice('Another guest took a seat you selected. Please check your selection.')
    }
  }, [seats, selected, pending, held.length, chosen.length])

  function toggle(id: string) {
    setNotice('')
    setSelected(current => current.includes(id)
      ? current.filter(item => item !== id)
      : [...current, id])
  }

  async function changeHold() {
    if (writing.current) return
    writing.current = true
    ++request.current
    setPending(true)
    setNotice('')
    try {
      const response = await fetch(api + '/hold', held.length ? { method: 'DELETE' } : {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ seatIds: chosen.map(seat => seat.id) }),
      })
      if (response.status === 409) {
        setNotice('Availability changed. Please check the updated seats.')
        setSelected([])
      } else if (response.ok) {
        apply(await response.json())
        setSelected([])
      } else {
        setNotice('The request was declined. Check your seats and try again.')
      }
    } catch {
      setNotice('The result is uncertain. Check the refreshed map before trying again.')
    } finally {
      writing.current = false
      setPending(false)
      void refresh() // Catch changes that arrived while sending the request.
    }
  }

  return { seats, held, chosen, online, failed, pending, seconds, notice, toggle, changeHold, refresh }
}
