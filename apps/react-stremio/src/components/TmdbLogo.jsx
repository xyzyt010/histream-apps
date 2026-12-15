import React from 'react';

export function TmdbLogo({ size = 'md', className = '' }) {
  const cls = `tmdb-logo tmdb-logo-${size} ${className}`.trim();
  return <img src="./icons/tmdb.svg" alt="TMDB" className={cls} draggable={false} />;
}
