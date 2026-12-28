import { useEffect, useState } from 'react';
import { Package } from 'lucide-react';

export default function ProductImage({
  src,
  alt,
  className = 'h-full w-full object-cover',
  placeholderClassName = 'h-full w-full flex flex-col items-center justify-center bg-ivory text-ink-muted',
  iconClassName = 'h-8 w-8 opacity-55',
}) {
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [src]);

  const normalizedSrc = typeof src === 'string' && src.trim().length > 0 ? src.trim() : null;

  if (!normalizedSrc || failed) {
    return (
      <div className={placeholderClassName} role="img" aria-label={alt || 'Product image unavailable'}>
        <Package className={iconClassName} />
      </div>
    );
  }

  return (
    <img
      src={normalizedSrc}
      alt={alt || 'Product'}
      className={className}
      onError={() => setFailed(true)}
    />
  );
}
