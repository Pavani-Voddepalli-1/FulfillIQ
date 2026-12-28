import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ShoppingBag, Search, Plus, Minus, Trash2, ArrowRight, Eye } from 'lucide-react';
import { fulfillIqApi } from '../api/fulfillIqApi';
import { extractApiError } from '../api/client';
import { useCart } from '../context/CartContext';
import { useToast } from '../context/ToastContext';
import PageHeader from '../components/PageHeader';
import ProductImage from '../components/ProductImage';
import Modal from '../components/Modal';
import Drawer from '../components/Drawer';
import ErrorBanner from '../components/ErrorBanner';
import EmptyState from '../components/EmptyState';
import { formatCurrency } from '../utils/formatters';

export default function ShopPage() {
  const { items: cartItems, totalItems, subtotal, addItem, updateQuantity, removeItem } = useCart();
  const toast = useToast();
  const navigate = useNavigate();

  const [products, setProducts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('ALL');
  const [selectedProduct, setSelectedProduct] = useState(null);
  const [cartOpen, setCartOpen] = useState(false);

  const loadProducts = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fulfillIqApi.getProducts();
      setProducts((data || []).filter((p) => p.active));
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadProducts();
  }, [loadProducts]);

  const categories = useMemo(() => {
    const set = new Set(products.map((p) => p.category || 'General'));
    return ['ALL', ...Array.from(set).sort()];
  }, [products]);

  const filtered = useMemo(() => {
    const term = search.trim().toLowerCase();
    return products.filter((p) => {
      if (category !== 'ALL' && (p.category || 'General') !== category) return false;
      if (!term) return true;
      return (
        p.name.toLowerCase().includes(term) ||
        p.sku.toLowerCase().includes(term) ||
        (p.description || '').toLowerCase().includes(term)
      );
    });
  }, [products, search, category]);

  const handleAdd = (product) => {
    addItem(product, 1);
    toast.success('Added to cart', `${product.name} is in your shopping cart.`);
  };

  const handleCheckout = () => {
    setCartOpen(false);
    navigate('/orders/new', {
      state: {
        prefillItems: cartItems.map((i) => ({ productId: String(i.productId), quantity: i.quantity })),
      },
    });
  };

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Catalogue"
        title="Shop Products"
        description="Browse available hardware and workspace essentials, review product specifications, and check out seamlessly."
        actions={
          <button type="button" onClick={() => setCartOpen(true)} className="btn-primary">
            <ShoppingBag className="h-4 w-4" />
            Cart ({totalItems})
          </button>
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadProducts} />}

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between border-b border-sand pb-4">
        <div className="flex flex-wrap gap-1.5">
          {categories.map((cat) => (
            <button
              key={cat}
              type="button"
              onClick={() => setCategory(cat)}
              className={`rounded-full px-3 py-1 text-xs font-semibold border transition-colors ${
                category === cat
                  ? 'bg-steel text-white border-steel'
                  : 'bg-paper text-ink-secondary border-divider hover:bg-cream'
              }`}
            >
              {cat === 'ALL' ? 'All Categories' : cat}
            </button>
          ))}
        </div>

        <div className="relative w-full sm:w-64">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
          <input
            type="search"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search products…"
            className="field-input pl-9 py-1.5 text-sm"
          />
        </div>
      </div>

      {loading ? (
        <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {[1, 2, 3].map((i) => (
            <div key={i} className="paper-panel overflow-hidden">
              <div className="skeleton-bar h-48 w-full" />
              <div className="p-5 space-y-2">
                <div className="skeleton-bar h-4 w-1/3" />
                <div className="skeleton-bar h-5 w-2/3" />
              </div>
            </div>
          ))}
        </div>
      ) : filtered.length === 0 ? (
        <EmptyState
          icon={ShoppingBag}
          title="No products match your search"
          description="Try selecting another category or clearing your search terms."
        />
      ) : (
        <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {filtered.map((product) => (
            <article
              key={product.id}
              className="paper-panel overflow-hidden flex flex-col group transition-all duration-200 hover:border-divider hover:shadow-elevated/40"
            >
              <button
                type="button"
                onClick={() => setSelectedProduct(product)}
                className="aspect-[16/11] bg-ivory border-b border-sand overflow-hidden text-left"
              >
                <ProductImage
                  src={product.imageUrl}
                  alt={product.name}
                  className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]"
                />
              </button>
              <div className="p-5 flex-1 flex flex-col justify-between space-y-4">
                <div>
                  <p className="text-[11px] uppercase tracking-[0.08em] text-ink-muted font-semibold">
                    {product.category || 'General'}
                  </p>
                  <h2 className="text-lg font-bold text-ink mt-0.5">{product.name}</h2>
                  {product.description && (
                    <p className="mt-1.5 text-sm text-ink-secondary line-clamp-2 leading-relaxed">
                      {product.description}
                    </p>
                  )}
                </div>

                <div className="flex items-center justify-between gap-3 border-t border-sand pt-3.5">
                  <span className="text-xl font-bold text-ink tabular-nums">
                    {formatCurrency(product.unitPrice)}
                  </span>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => setSelectedProduct(product)}
                      className="btn-ghost text-xs"
                      aria-label={`View ${product.name}`}
                    >
                      <Eye className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => handleAdd(product)}
                      className="btn-primary text-xs py-1.5 px-3"
                    >
                      <Plus className="h-3.5 w-3.5" /> Add
                    </button>
                  </div>
                </div>
              </div>
            </article>
          ))}
        </div>
      )}

      {/* Product Detail Modal */}
      <Modal
        open={Boolean(selectedProduct)}
        onClose={() => setSelectedProduct(null)}
        title={selectedProduct?.name || ''}
        subtitle={selectedProduct ? `${selectedProduct.category} · ${selectedProduct.sku}` : ''}
        maxWidth="max-w-lg"
      >
        {selectedProduct && (
          <div className="space-y-4">
            <div className="aspect-[16/10] bg-ivory rounded-md overflow-hidden border border-sand">
              <ProductImage
                src={selectedProduct.imageUrl}
                alt={selectedProduct.name}
                className="h-full w-full object-cover"
              />
            </div>
            <p className="text-sm text-ink-secondary leading-relaxed">
              {selectedProduct.description || 'Quality workspace hardware ready for fulfilment.'}
            </p>
            <div className="flex items-center justify-between border-t border-sand pt-4">
              <span className="text-2xl font-bold text-ink tabular-nums">
                {formatCurrency(selectedProduct.unitPrice)}
              </span>
              <button
                type="button"
                onClick={() => {
                  handleAdd(selectedProduct);
                  setSelectedProduct(null);
                }}
                className="btn-primary"
              >
                <ShoppingBag className="h-4 w-4" /> Add to Cart
              </button>
            </div>
          </div>
        )}
      </Modal>

      {/* Shopping Cart Drawer */}
      <Drawer
        open={cartOpen}
        onClose={() => setCartOpen(false)}
        title="Shopping Cart"
        subtitle={`${totalItems} item(s) selected`}
      >
        {cartItems.length === 0 ? (
          <EmptyState
            icon={ShoppingBag}
            title="Your cart is empty"
            description="Add products from the catalogue to proceed to checkout."
          />
        ) : (
          <div className="flex flex-col h-full justify-between gap-6">
            <div className="divide-y divide-sand border-b border-sand">
              {cartItems.map((item) => (
                <div key={item.productId} className="py-4 flex items-center gap-3.5">
                  <div className="h-14 w-14 rounded border border-sand overflow-hidden shrink-0 bg-ivory">
                    <ProductImage
                      src={products.find((p) => p.id === item.productId)?.imageUrl || item.imageUrl}
                      alt={item.name}
                      className="h-full w-full object-cover"
                      iconClassName="h-5 w-5 opacity-55"
                    />
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="font-bold text-sm text-ink truncate">{item.name}</p>
                    <p className="text-xs text-ink-muted tabular-nums">
                      {formatCurrency(item.unitPrice)} each
                    </p>
                    <div className="mt-2 inline-flex items-center rounded border border-divider bg-paper">
                      <button
                        type="button"
                        onClick={() => updateQuantity(item.productId, item.quantity - 1)}
                        className="p-1 text-ink-secondary hover:bg-cream"
                        aria-label="Decrease quantity"
                      >
                        <Minus className="h-3.5 w-3.5" />
                      </button>
                      <span className="px-2.5 text-xs font-bold tabular-nums">{item.quantity}</span>
                      <button
                        type="button"
                        onClick={() => updateQuantity(item.productId, item.quantity + 1)}
                        className="p-1 text-ink-secondary hover:bg-cream"
                        aria-label="Increase quantity"
                      >
                        <Plus className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                  <div className="text-right space-y-1 shrink-0">
                    <p className="text-sm font-bold text-ink tabular-nums">
                      {formatCurrency(item.unitPrice * item.quantity)}
                    </p>
                    <button
                      type="button"
                      onClick={() => removeItem(item.productId)}
                      className="text-ink-muted hover:text-burgundy p-1"
                      aria-label={`Remove ${item.name}`}
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>

            <div className="space-y-4">
              <div className="flex items-center justify-between text-base font-bold text-ink">
                <span>Estimated Subtotal</span>
                <span className="tabular-nums">{formatCurrency(subtotal)}</span>
              </div>
              <p className="text-xs text-ink-muted">
                Handling fee is calculated upon order placement based on the assigned fulfilment centre.
              </p>
              <button type="button" onClick={handleCheckout} className="btn-primary w-full py-2.5">
                Proceed to Checkout <ArrowRight className="h-4 w-4" />
              </button>
            </div>
          </div>
        )}
      </Drawer>
    </div>
  );
}
