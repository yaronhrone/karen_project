import React, { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom';
import { getPromotions } from '../../service/apiService';
import './PromotionsBanner.css';

const ROTATE_MS = 6000;

// Light text on a dark background (a picture, or a dark colour), dark text otherwise.
const isDarkBackground = (p) => {
  if (p.background_image) return true;
  const m = /^#([0-9a-f]{6})$/i.exec(p.background_color || '');
  if (!m) return false;
  const n = parseInt(m[1], 16);
  const luminance = (0.299 * (n >> 16) + 0.587 * ((n >> 8) & 255) + 0.114 * (n & 255)) / 255;
  return luminance < 0.55;
};

// The "מבצעים" strip at the top of the home page. One card at a time, rotating
// by itself when Keren has more than one promotion running. Renders nothing at
// all while there is no promotion (or the request fails), so the page is
// unchanged on days without one.
function PromotionsBanner() {
  const navigate = useNavigate();
  const [promotions, setPromotions] = useState([]);
  const [index, setIndex] = useState(0);
  const [paused, setPaused] = useState(false);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    let cancelled = false;
    getPromotions()
      .then(({ data }) => { if (!cancelled && Array.isArray(data)) setPromotions(data); })
      .catch(() => {});
    return () => { cancelled = true; };
  }, []);

  useEffect(() => {
    if (promotions.length < 2 || paused) return undefined;
    const timer = setInterval(() => setIndex((i) => (i + 1) % promotions.length), ROTATE_MS);
    return () => clearInterval(timer);
  }, [promotions.length, paused]);

  if (promotions.length === 0) return null;
  const current = promotions[index % promotions.length];
  const go = (step) => setIndex((index + step + promotions.length) % promotions.length);

  const copyCode = async () => {
    try {
      await navigator.clipboard.writeText(current.coupon_code);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch { /* clipboard blocked: the code is still shown on the card */ }
  };

  return (
    <section
      className='promo'
      aria-label='מבצעים'
      onMouseEnter={() => setPaused(true)}
      onMouseLeave={() => setPaused(false)}
    >
      <div
        className={`promo-card ${isDarkBackground(current) ? 'promo-dark' : ''} ${current.background_image ? 'promo-has-bg' : ''}`}
        key={current.id}
        style={{
          backgroundColor: current.background_color || undefined,
          backgroundImage: current.background_image ? `url(${current.background_image})` : undefined,
        }}
      >
        <div className='promo-inner'>
          {current.image && <img className='promo-image' src={current.image} alt={current.title} />}
          <div className='promo-body'>
            <span className='promo-tag'>מבצעים וחידושים</span>
            <h2 className='promo-title'>{current.title}</h2>
            {current.text && <p className='promo-text'>{current.text}</p>}
            <div className='promo-actions'>
              {current.coupon_code && (
                <button type='button' className='promo-coupon' onClick={copyCode} title='לחצו להעתקה'>
                  קוד קופון: <strong dir='ltr'>{current.coupon_code}</strong>
                  <span className='promo-copied'>{copied ? 'הועתק ✓' : 'העתקה'}</span>
                </button>
              )}
              {current.item_id && (
                <button type='button' className='btn' onClick={() => navigate(`/search/${current.item_id}`)}>
                  לצפייה במוצר
                </button>
              )}
            </div>
          </div>
        </div>
      </div>
      {promotions.length > 1 && (
        <div className='promo-nav'>
          <button type='button' aria-label='הקודם' onClick={() => go(-1)}>›</button>
          {promotions.map((p, i) => (
            <button
              key={p.id}
              type='button'
              aria-label={`מבצע ${i + 1}`}
              className={`promo-dot ${i === index % promotions.length ? 'on' : ''}`}
              onClick={() => setIndex(i)}
            />
          ))}
          <button type='button' aria-label='הבא' onClick={() => go(1)}>‹</button>
        </div>
      )}
    </section>
  )
}

export default PromotionsBanner
