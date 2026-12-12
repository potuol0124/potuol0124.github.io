import { ListItem } from '@ui';
import { STYLE_BY_ID, formatDistance, walkMinutes } from '../lib/styles';
import type { Place } from '../lib/types';

interface Props {
  place: Place;
  highlighted?: boolean;
  onOpen: (place: Place) => void;
}

export function PlaceRow({ place, highlighted, onOpen }: Props) {
  const emoji = place.style ? STYLE_BY_ID[place.style].emoji : '🍽️';
  const meta = `${place.category} · ${formatDistance(place.distance)} · 도보 ${walkMinutes(place.distance)}분`;

  return (
    <ListItem
      id={`place-${place.id}`}
      highlighted={highlighted}
      left={
        <span className="place-emoji" aria-hidden>
          {emoji}
        </span>
      }
      title={place.name}
      subtitle={meta}
      right={
        place.rating != null ? (
          <span className="place-rating" aria-label={`별점 ${place.rating}점, 리뷰 ${place.ratingCount ?? 0}개`}>
            <span className="star">★</span> {place.rating.toFixed(1)}
            {place.ratingCount != null && <span className="count">({place.ratingCount.toLocaleString()})</span>}
          </span>
        ) : undefined
      }
      onClick={() => onOpen(place)}
    />
  );
}
