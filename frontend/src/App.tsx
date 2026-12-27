import { CalendarDays, Clock3, LockKeyhole, MapPin, Ticket, Timer, X } from 'lucide-react'
import { useShow, type Seat } from './useShow'
import poster from './quartet.svg'

function price(cents: number) {
  return '$' + (cents / 100).toFixed(cents % 100 ? 2 : 0)
}

function countdown(seconds: number) {
  return Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0')
}

function SeatButton({ seat, selected, disabled, onToggle }: {
  seat: Seat
  selected: boolean
  disabled: boolean
  onToggle: (id: string) => void
}) {
  const status = seat.mine ? 'yours' : selected ? 'selected' : seat.status.toLowerCase()
  const label = `Seat ${seat.id}, ${price(seat.priceCents)}, ${status}`
  return (
    <button
      type="button"
      className={'seat ' + status}
      aria-label={label}
      aria-pressed={selected || seat.mine}
      title={label}
      disabled={disabled || seat.status !== 'AVAILABLE'}
      onClick={() => onToggle(seat.id)}
    >
      {status === 'booked' ? <X size={14} aria-hidden /> :
        status === 'held' ? <LockKeyhole size={13} aria-hidden /> : seat.id.slice(1)}
    </button>
  )
}

export default function App() {
  const { seats, held, chosen, online, failed, pending, seconds, notice,
    toggle, changeHold, refresh } = useShow()
  const holding = held.length > 0
  const summary = holding ? held : chosen
  const total = summary.reduce((sum, seat) => sum + seat.priceCents, 0)
  const available = seats.filter(seat => seat.status === 'AVAILABLE').length
  const live = online && !failed

  return (
    <>
      <header>
        <div className="wrap bar">
          <div className="brand">
            <svg width="34" height="34" viewBox="0 0 34 34" fill="none" aria-hidden>
              <g stroke="currentColor" strokeWidth="4" strokeLinecap="round">
                <path d="M3 14v6 M10 8v18 M17 3v28 M24 8v18 M31 14v6" />
              </g>
            </svg>
            Cadence
          </div>
          <span role="status" className={'connection' + (live ? ' live' : '')}>
            {live ? 'Live updates' : failed ? 'Offline' : 'Connecting…'}
          </span>
        </div>
      </header>
      <main className="wrap">
        <h1>The Blue Hour Quartet</h1>
        <div className="details">
          <span><CalendarDays />Sat, Apr 17, 2027</span>
          <span><Clock3 />8:00 PM</span>
          <span><MapPin />Meridian Hall, Chicago</span>
        </div>

        <div className="layout">
          <section className="panel floor" aria-labelledby="floor-title">
            <div className="heading">
              <h2 id="floor-title">Choose your seats</h2>
              {seats.length > 0 && <span>{available} available</span>}
            </div>
            <div className="stage">Stage</div>
            {failed && (
              <div className="notice" role="alert">
                Couldn’t refresh seats. Check that Spring Boot is running.{' '}
                <button onClick={refresh}>Retry</button>
              </div>
            )}
            {!seats.length && !failed && <p role="status">Loading seats…</p>}
            {seats.length > 0 && (
              <div className="map">
                {['A', 'B', 'C', 'D', 'E'].map(row => {
                  const places = seats.filter(seat => seat.id.startsWith(row))
                  return (
                    <div className="row" key={row}>
                      <span>{row}</span>
                      {places.map(seat => {
                        const selected = chosen.includes(seat)
                        return (
                          <SeatButton key={seat.id} seat={seat} selected={selected}
                            disabled={failed || pending || holding || (!selected && chosen.length >= 6)}
                            onToggle={toggle} />
                        )
                      })}
                      <span>{price(places[0].priceCents)}</span>
                    </div>
                  )
                })}
              </div>
            )}
            <div className="legend" aria-label="Seat key">
              <span><i className="available" />Available</span>
              <span><i className="selected" />{holding ? 'Yours' : 'Selected'}</span>
              <span><i className="held"><LockKeyhole size={10} /></i>Held</span>
              <span><i className="booked"><X size={12} /></i>Booked</span>
            </div>
          </section>

          <aside className="panel summary" aria-labelledby="summary-title">
            <img className="print" src={poster} alt="" />
            <div className="order">
              <div className="heading">
                <h2 id="summary-title">{holding ? 'Your hold' : 'Your selection'}</h2>
                <span>{summary.length} / 6 seats</span>
              </div>
              <div className="picks" aria-live="polite">
                {summary.length > 0
                  ? summary.map(seat => <span key={seat.id}>{seat.id}</span>)
                  : 'Choose up to 6 seats on the map.'}
              </div>
              <div className="price">
                <span>Total <small>USD</small></span>
                <strong>{price(total)}</strong>
              </div>
              {notice && <p className="notice" role="alert">{notice}</p>}
              <button type="button" className="action"
                disabled={failed || pending || !summary.length} onClick={changeHold}>
                <Ticket size={20} aria-hidden />
                {pending ? 'Updating…' : holding ? 'Release seats' : 'Hold seats'}
              </button>
              <p className="timer">
                <Timer size={16} aria-hidden />
                {holding ? <>Hold expires in <b role="timer">{countdown(seconds)}</b></>
                  : 'Seats are held for 5 minutes.'}
              </p>
            </div>
          </aside>
        </div>
        <footer>Local demo · Holds are temporary. No payment or ticket purchase.</footer>
      </main>
    </>
  )
}
