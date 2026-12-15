import React from 'react';
import { img, ratingText } from '../lib/api.js';
import { TmdbLogo } from './TmdbLogo.jsx';
import { ChevronRightIcon, CloseIcon, PlayIcon, TicketIcon } from './Icons.jsx';

export const Spinner = ({ label = 'Loading…' }) => (
  <div className="st-spin">
    <div className="st-ring" />
    {label ? <span>{label}</span> : null}
  </div>
);

/**
 * Stremio-faithful Poster Card.
 * - board: clean poster (matches Stremio desktop/mobile screenshots — no text clutter below)
 * - grid: poster + title + year & clean TMDB logo score (or character role) below
 * - continue: centered play ring (turns green on hover), bottom progress bar, +N episode badge, remove button
 */
export function PosterCard({
  item,
  variant = 'board',
  selected = false,
  inCinema = false,
  badgeText = '',
  progress = null,
  subText = '',
  onOpen,
  onPlay,
  onRemove,
}) {
  const poster = img(item.posterPath, 'w500');
  const isPerson = item.mediaType === 'person';
  const score = ratingText(item.rating);

  return (
    <div
      className={`st-card st-card-${variant}${selected ? ' is-selected' : ''}`}
      onClick={() => onOpen?.(item)}
      role="button"
      tabIndex={0}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          onOpen?.(item);
        }
      }}
      aria-label={item.title}
    >
      <div className={`st-poster${isPerson ? ' is-person' : ''}`}>
        {poster ? (
          <img src={poster} alt={item.title} loading="lazy" draggable={false} />
        ) : (
          <span className="st-poster-fallback">{(item.title || '?').slice(0, 2).toUpperCase()}</span>
        )}

        {inCinema && (
          <span className="st-cinema-badge">
            <TicketIcon size={11} />
            IN CINEMA
          </span>
        )}

        {badgeText && <span className="st-ep-badge">{badgeText}</span>}

        {variant === 'continue' && (
          <button
            type="button"
            className="st-cw-play"
            onClick={(e) => {
              e.stopPropagation();
              onPlay?.(item);
            }}
            aria-label={`Resume ${item.title}`}
          >
            <PlayIcon size={22} />
          </button>
        )}

        {variant !== 'continue' && !isPerson && onPlay && (
          <button
            type="button"
            className="st-hover-play"
            onClick={(e) => {
              e.stopPropagation();
              onPlay(item);
            }}
            aria-label={`Play ${item.title}`}
          >
            <span><PlayIcon size={20} /></span>
          </button>
        )}

        {onRemove && (
          <button
            type="button"
            className="st-card-remove"
            onClick={(e) => {
              e.stopPropagation();
              onRemove(item);
            }}
            aria-label={`Remove ${item.title}`}
            title="Remove"
          >
            <CloseIcon size={12} />
          </button>
        )}

        {progress != null && progress > 0 && (
          <span className="st-card-progress">
            <i style={{ width: `${Math.min(100, Math.max(4, progress))}%` }} />
          </span>
        )}
      </div>

      {variant !== 'board' && variant !== 'continue' && (
        <div className="st-card-copy">
          <div className="st-card-title">{item.title}</div>
          <div className="st-card-meta">
            {subText ? (
              <span className="st-card-sub">{subText}</span>
            ) : isPerson ? (
              <span>Artist</span>
            ) : (
              <>
                {item.year ? <span>{item.year}</span> : null}
                {item.year && score ? <span className="st-dot">·</span> : null}
                {score ? (
                  <span className="st-tmdb-inline">
                    <TmdbLogo size="sm" />
                    <span>{score}</span>
                  </span>
                ) : null}
              </>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

export function BoardRow({ title, items = [], seeAllHref, inCinema = false, onOpen, onPlay, onRemove, variant = 'board' }) {
  if (!items.length) return null;
  return (
    <section className="st-row">
      <div className="st-row-head">
        <h2>{title}</h2>
        {seeAllHref && (
          <a href={seeAllHref} className="st-see-all">
            <span>See all</span>
            <ChevronRightIcon size={15} />
          </a>
        )}
      </div>
      <div className="st-scroller">
        {items.map((item, idx) => {
          const pct = item.duration ? Math.min(100, Math.round(((item.progress || 0) / item.duration) * 100)) : (variant === 'continue' ? 28 : null);
          const badge = variant === 'continue' && item.mediaType === 'tv' && item.episode
            ? `S${item.season || 1} E${item.episode}`
            : '';
          return (
            <PosterCard
              key={`${item.mediaType}-${item.id}-${idx}`}
              item={item}
              variant={variant}
              inCinema={inCinema}
              badgeText={badge}
              progress={pct}
              onOpen={onOpen}
              onPlay={onPlay}
              onRemove={onRemove}
            />
          );
        })}
      </div>
    </section>
  );
}
