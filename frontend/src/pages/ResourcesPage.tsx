import { useCallback, useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import {
  ArrowRightLeft,
  CheckCircle2,
  Package,
  Plus,
  RefreshCw,
} from 'lucide-react';
import { resourceApi, shelterApi } from '../api/endpoints';
import { ErrorBanner } from '../components/ErrorBanner';
import { StatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { RESOURCE_CATEGORIES } from '../types/api';
import type {
  ResourceAllocationResponse,
  ResourceCategory,
  ResourceResponse,
  ShelterResponse,
} from '../types/api';
import { formatDateTime, formatEnumLabel } from '../utils/format';

function getStockBarClass(resource: ResourceResponse): string {
  if (resource.lowStock || resource.stockPercent < 20) {
    return 'progress-danger';
  }
  if (resource.stockPercent < 45) {
    return 'progress-warning';
  }
  return 'progress-ok';
}

export function ResourcesPage() {
  const { hasRole } = useAuth();
  const canManageResources = hasRole('RESOURCE_MANAGER', 'AUTHORITY');
  const canViewAllocations = hasRole('RESOURCE_MANAGER', 'AUTHORITY', 'COORDINATOR');

  const [resources, setResources] = useState<ResourceResponse[]>([]);
  const [allResources, setAllResources] = useState<ResourceResponse[]>([]);
  const [shelters, setShelters] = useState<ShelterResponse[]>([]);
  const [allocations, setAllocations] = useState<ResourceAllocationResponse[]>([]);

  const [categoryFilter, setCategoryFilter] = useState<ResourceCategory | ''>('');
  const [lowStockOnly, setLowStockOnly] = useState(false);
  const [allocationShelterFilter, setAllocationShelterFilter] = useState('');

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [newName, setNewName] = useState('');
  const [newCategory, setNewCategory] = useState<ResourceCategory>('FOOD');
  const [newUnit, setNewUnit] = useState('packets');
  const [newWarehouse, setNewWarehouse] = useState('');
  const [newInitialStock, setNewInitialStock] = useState('100');
  const [creatingResource, setCreatingResource] = useState(false);

  const [restockResourceId, setRestockResourceId] = useState('');
  const [restockQty, setRestockQty] = useState('100');
  const [restocking, setRestocking] = useState(false);

  const [allocResourceId, setAllocResourceId] = useState('');
  const [allocShelterId, setAllocShelterId] = useState('');
  const [allocQty, setAllocQty] = useState('50');
  const [allocPrePositioned, setAllocPrePositioned] = useState(false);
  const [allocNotes, setAllocNotes] = useState('');
  const [allocating, setAllocating] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const hasInventoryFilter = Boolean(categoryFilter || lowStockOnly);
      const parsedAllocShelter = allocationShelterFilter
        ? Number(allocationShelterFilter)
        : undefined;

      let primaryError: unknown = null;
      const [inventoryRes, unfilteredRes, shelterRes, allocationRes] = await Promise.allSettled([
        resourceApi.list({
          category: categoryFilter || undefined,
          lowStockOnly: lowStockOnly || undefined,
        }),
        hasInventoryFilter ? resourceApi.list() : Promise.resolve(null),
        canManageResources || canViewAllocations ? shelterApi.list() : Promise.resolve([]),
        canViewAllocations
          ? resourceApi.listAllocations(parsedAllocShelter)
          : Promise.resolve([]),
      ]);

      if (inventoryRes.status === 'fulfilled') {
        const filteredInventory = inventoryRes.value;
        const fullInventory =
          unfilteredRes.status === 'fulfilled' && unfilteredRes.value
            ? unfilteredRes.value
            : filteredInventory;

        setResources(filteredInventory);
        setAllResources(fullInventory);

        setRestockResourceId((prev) => {
          if (prev && fullInventory.some((r) => String(r.id) === prev)) {
            return prev;
          }
          return fullInventory[0] ? String(fullInventory[0].id) : '';
        });

        setAllocResourceId((prev) => {
          if (prev && fullInventory.some((r) => String(r.id) === prev)) {
            return prev;
          }
          const inStock = fullInventory.find((r) => r.availableStock > 0);
          return inStock ? String(inStock.id) : '';
        });
      } else {
        primaryError = inventoryRes.reason;
      }

      if (shelterRes.status === 'fulfilled') {
        const shelterList = shelterRes.value;
        setShelters(shelterList);
        const openShelters = shelterList.filter((s) => s.status !== 'CLOSED');
        setAllocShelterId((prev) => {
          if (prev && openShelters.some((s) => String(s.id) === prev)) {
            return prev;
          }
          return openShelters[0] ? String(openShelters[0].id) : '';
        });
      } else if (!primaryError) {
        primaryError = shelterRes.reason;
      }

      if (allocationRes.status === 'fulfilled') {
        setAllocations(allocationRes.value);
      } else if (!primaryError) {
        primaryError = allocationRes.reason;
      }

      if (primaryError) {
        setError(primaryError);
      }
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, [categoryFilter, lowStockOnly, allocationShelterFilter, canManageResources, canViewAllocations]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const stats = useMemo(() => {
    const lowStockCount = allResources.filter((r) => r.lowStock).length;
    const totalAvailableUnits = allResources.reduce((acc, r) => acc + r.availableStock, 0);
    return {
      totalItems: allResources.length,
      lowStockCount,
      totalAvailableUnits,
      allocationsCount: allocations.length,
    };
  }, [allResources, allocations]);

  const selectedAllocResource = useMemo(
    () => allResources.find((r) => String(r.id) === allocResourceId) ?? null,
    [allResources, allocResourceId],
  );

  async function handleCreateResource(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setNotice(null);

    const parsedInitial = Number(newInitialStock);
    if (!Number.isInteger(parsedInitial) || parsedInitial < 1 || parsedInitial > 10000000) {
      setError('Initial stock must be a whole number between 1 and 10,000,000.');
      return;
    }

    setCreatingResource(true);
    try {
      const created = await resourceApi.create({
        name: newName.trim(),
        category: newCategory,
        unit: newUnit.trim(),
        warehouseLocation: newWarehouse.trim(),
        initialStock: parsedInitial,
      });
      setNotice(
        `Added "${created.name}" (${created.availableStock} ${created.unit} at ${created.warehouseLocation}).`,
      );
      setNewName('');
      setNewWarehouse('');
      setNewInitialStock('100');
      await loadData();
    } catch (err) {
      setError(err);
    } finally {
      setCreatingResource(false);
    }
  }

  async function handleRestock(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setNotice(null);

    if (!restockResourceId) {
      setError('Select a supply item to restock.');
      return;
    }

    const parsedQty = Number(restockQty);
    if (!Number.isInteger(parsedQty) || parsedQty < 1 || parsedQty > 10000000) {
      setError('Restock quantity must be a whole number between 1 and 10,000,000.');
      return;
    }

    setRestocking(true);
    try {
      const updated = await resourceApi.restock(Number(restockResourceId), {
        quantity: parsedQty,
      });
      setNotice(
        `Added +${parsedQty} ${updated.unit} to "${updated.name}". Current stock: ${updated.availableStock}/${updated.initialStock} (${updated.stockPercent.toFixed(1)}%).`,
      );
      await loadData();
    } catch (err) {
      setError(err);
    } finally {
      setRestocking(false);
    }
  }

  async function handleAllocate(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setNotice(null);

    if (!allocResourceId || !allocShelterId) {
      setError('Select both a supply item and a destination shelter.');
      return;
    }

    const parsedQty = Number(allocQty);
    if (!Number.isInteger(parsedQty) || parsedQty < 1 || parsedQty > 10000000) {
      setError('Allocation quantity must be a whole number between 1 and 10,000,000.');
      return;
    }

    setAllocating(true);
    try {
      const allocation = await resourceApi.allocate({
        resourceId: Number(allocResourceId),
        shelterId: Number(allocShelterId),
        quantity: parsedQty,
        prePositioned: allocPrePositioned,
        notes: allocNotes.trim() || null,
      });
      setNotice(
        `Dispatched ${allocation.quantity} ${allocation.unit} of "${allocation.resourceName}" to "${allocation.shelterName}"${
          allocation.prePositioned ? ' (pre-positioned)' : ''
        }.`,
      );
      setAllocNotes('');
      setAllocPrePositioned(false);
      await loadData();
    } catch (err) {
      setError(err);
    } finally {
      setAllocating(false);
    }
  }

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div>
          <h2 className="page-title">Relief Supplies &amp; Allocations</h2>
          <p className="page-subtitle">
            Track warehouse inventory, watch items below 20% stock, restock depots, and allocate
            supplies to shelters.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void loadData()}
            disabled={loading}
          >
            <RefreshCw size={14} className={loading ? 'spin' : ''} aria-hidden="true" />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      {error ? <ErrorBanner error={error} onDismiss={() => setError(null)} /> : null}

      {notice && (
        <div className="alert-banner alert-success" role="status">
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
            <CheckCircle2 size={16} aria-hidden="true" />
            <span>{notice}</span>
          </span>
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={() => setNotice(null)}
          >
            Dismiss
          </button>
        </div>
      )}

      <div className="stats-grid">
        <div className="stat-tile stat-tile-info">
          <span className="stat-label">Supply items</span>
          <span className="stat-value">{stats.totalItems}</span>
          <span className="stat-meta">Across all depots</span>
        </div>
        <div className={`stat-tile ${stats.lowStockCount > 0 ? 'stat-tile-danger' : 'stat-tile-info'}`}>
          <span className="stat-label">Low stock (&lt;20%)</span>
          <span className="stat-value">{stats.lowStockCount}</span>
          <span className="stat-meta">Needs replenishment</span>
        </div>
        <div className="stat-tile stat-tile-info">
          <span className="stat-label">Available units</span>
          <span className="stat-value">{stats.totalAvailableUnits.toLocaleString()}</span>
          <span className="stat-meta">Ready for shelter dispatch</span>
        </div>
        {canViewAllocations && (
          <div className="stat-tile stat-tile-info">
            <span className="stat-label">Shelter dispatches</span>
            <span className="stat-value">{stats.allocationsCount}</span>
            <span className="stat-meta">Recorded transfers</span>
          </div>
        )}
      </div>

      {canManageResources && (
        <div className="grid-3">
          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">Add Supply Item</h3>
                <p className="card-subtitle">Register a new item in warehouse stock.</p>
              </div>
            </div>
            <div className="card-body">
              <form className="form-grid" onSubmit={(e) => void handleCreateResource(e)}>
                <div className="form-group">
                  <label className="form-label" htmlFor="res-name">
                    Item name
                  </label>
                  <input
                    id="res-name"
                    type="text"
                    className="form-control"
                    value={newName}
                    onChange={(e) => setNewName(e.target.value)}
                    maxLength={150}
                    placeholder="High-energy ration packs"
                    required
                  />
                </div>
                <div className="form-row">
                  <div className="form-group">
                    <label className="form-label" htmlFor="res-category">
                      Category
                    </label>
                    <select
                      id="res-category"
                      className="form-select"
                      value={newCategory}
                      onChange={(e) => setNewCategory(e.target.value as ResourceCategory)}
                    >
                      {RESOURCE_CATEGORIES.map((cat) => (
                        <option key={cat} value={cat}>
                          {formatEnumLabel(cat)}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="res-unit">
                      Unit
                    </label>
                    <input
                      id="res-unit"
                      type="text"
                      className="form-control"
                      value={newUnit}
                      onChange={(e) => setNewUnit(e.target.value)}
                      maxLength={40}
                      placeholder="packets, liters, kits"
                      required
                    />
                  </div>
                </div>
                <div className="form-row">
                  <div className="form-group">
                    <label className="form-label" htmlFor="res-warehouse">
                      Warehouse
                    </label>
                    <input
                      id="res-warehouse"
                      type="text"
                      className="form-control"
                      value={newWarehouse}
                      onChange={(e) => setNewWarehouse(e.target.value)}
                      maxLength={150}
                      placeholder="Central Warehouse A"
                      required
                    />
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="res-initial">
                      Initial stock
                    </label>
                    <input
                      id="res-initial"
                      type="number"
                      className="form-control"
                      min={1}
                      max={10000000}
                      value={newInitialStock}
                      onChange={(e) => setNewInitialStock(e.target.value)}
                      required
                    />
                  </div>
                </div>
                <div>
                  <button type="submit" className="btn btn-primary" disabled={creatingResource}>
                    <Plus size={15} aria-hidden="true" />
                    <span>{creatingResource ? 'Adding...' : 'Add item'}</span>
                  </button>
                </div>
              </form>
            </div>
          </section>

          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">Restock Inventory</h3>
                <p className="card-subtitle">
                  Add incoming units and clear low-stock alerts above 20%.
                </p>
              </div>
            </div>
            <div className="card-body">
              <form className="form-grid" onSubmit={(e) => void handleRestock(e)}>
                <div className="form-group">
                  <label className="form-label" htmlFor="restock-resource">
                    Supply item
                  </label>
                  <select
                    id="restock-resource"
                    className="form-select"
                    value={restockResourceId}
                    onChange={(e) => setRestockResourceId(e.target.value)}
                    required
                  >
                    <option value="">Select item...</option>
                    {allResources.map((r) => (
                      <option key={r.id} value={r.id}>
                        {r.name} ({r.availableStock}/{r.initialStock} {r.unit} · {r.stockPercent.toFixed(1)}%)
                      </option>
                    ))}
                  </select>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="restock-qty">
                    Quantity to add
                  </label>
                  <input
                    id="restock-qty"
                    type="number"
                    className="form-control"
                    min={1}
                    max={10000000}
                    value={restockQty}
                    onChange={(e) => setRestockQty(e.target.value)}
                    required
                  />
                </div>
                <div>
                  <button
                    type="submit"
                    className="btn btn-success"
                    disabled={restocking || !restockResourceId}
                  >
                    <Plus size={15} aria-hidden="true" />
                    <span>{restocking ? 'Updating...' : 'Add stock'}</span>
                  </button>
                </div>
              </form>
            </div>
          </section>

          <section className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">Allocate to Shelter</h3>
                <p className="card-subtitle">
                  Transfer supplies from warehouse stock to an open shelter.
                </p>
              </div>
            </div>
            <div className="card-body">
              <form className="form-grid" onSubmit={(e) => void handleAllocate(e)}>
                <div className="form-group">
                  <label className="form-label" htmlFor="alloc-resource">
                    Item
                  </label>
                  <select
                    id="alloc-resource"
                    className="form-select"
                    value={allocResourceId}
                    onChange={(e) => setAllocResourceId(e.target.value)}
                    required
                  >
                    <option value="">Select item...</option>
                    {allResources.map((r) => (
                      <option key={r.id} value={r.id} disabled={r.availableStock <= 0}>
                        {r.name} — {r.availableStock} {r.unit} available
                      </option>
                    ))}
                  </select>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="alloc-shelter">
                    Destination shelter
                  </label>
                  <select
                    id="alloc-shelter"
                    className="form-select"
                    value={allocShelterId}
                    onChange={(e) => setAllocShelterId(e.target.value)}
                    required
                  >
                    <option value="">Select shelter...</option>
                    {shelters.map((s) => (
                      <option key={s.id} value={s.id} disabled={s.status === 'CLOSED'}>
                        {s.name} ({formatEnumLabel(s.status)} · {s.currentOccupancy}/{s.maxCapacity})
                      </option>
                    ))}
                  </select>
                </div>
                <div className="form-row">
                  <div className="form-group">
                    <label className="form-label" htmlFor="alloc-qty">
                      Quantity
                      {selectedAllocResource ? ` (${selectedAllocResource.unit})` : ''}
                    </label>
                    <input
                      id="alloc-qty"
                      type="number"
                      className="form-control"
                      min={1}
                      max={10000000}
                      value={allocQty}
                      onChange={(e) => setAllocQty(e.target.value)}
                      required
                    />
                  </div>
                  <div className="form-group" style={{ justifyContent: 'flex-end' }}>
                    <label className="form-checkbox" htmlFor="alloc-prepositioned">
                      <input
                        id="alloc-prepositioned"
                        type="checkbox"
                        checked={allocPrePositioned}
                        onChange={(e) => setAllocPrePositioned(e.target.checked)}
                      />
                      <span>Pre-positioned staging</span>
                    </label>
                  </div>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="alloc-notes">
                    Notes (optional)
                  </label>
                  <input
                    id="alloc-notes"
                    type="text"
                    className="form-control"
                    maxLength={500}
                    value={allocNotes}
                    onChange={(e) => setAllocNotes(e.target.value)}
                    placeholder="Cyclone landfall staging"
                  />
                </div>
                <div>
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={allocating || !allocResourceId || !allocShelterId}
                  >
                    <ArrowRightLeft size={15} aria-hidden="true" />
                    <span>{allocating ? 'Allocating...' : 'Dispatch supplies'}</span>
                  </button>
                </div>
              </form>
            </div>
          </section>
        </div>
      )}

      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">
              <Package size={16} style={{ verticalAlign: 'text-bottom', marginRight: 6 }} />
              Warehouse Inventory
            </h3>
            <p className="card-subtitle">
              Supplies below 20% remaining stock trigger low-stock warnings.
            </p>
          </div>
          <div className="filter-bar">
            <div className="form-group">
              <label className="form-label" htmlFor="res-category-filter">
                Category
              </label>
              <select
                id="res-category-filter"
                className="form-select"
                value={categoryFilter}
                onChange={(e) => setCategoryFilter(e.target.value as ResourceCategory | '')}
              >
                <option value="">All categories</option>
                {RESOURCE_CATEGORIES.map((cat) => (
                  <option key={cat} value={cat}>
                    {formatEnumLabel(cat)}
                  </option>
                ))}
              </select>
            </div>
            <label className="form-checkbox" htmlFor="low-stock-toggle" style={{ paddingBottom: 8 }}>
              <input
                id="low-stock-toggle"
                type="checkbox"
                checked={lowStockOnly}
                onChange={(e) => setLowStockOnly(e.target.checked)}
              />
              <span>Low stock only (&lt;20%)</span>
            </label>
          </div>
        </div>

        <div className="table-container">
          {loading && resources.length === 0 ? (
            <div className="loading-panel">
              <div className="spinner" aria-hidden="true" />
              <span>Loading warehouse inventory...</span>
            </div>
          ) : resources.length === 0 ? (
            <div className="empty-state">No supplies match the current filter.</div>
          ) : (
            <table className="data-table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Item &amp; depot</th>
                  <th>Category</th>
                  <th>On hand</th>
                  <th>Stock level</th>
                  <th>Alert state</th>
                  <th>Updated</th>
                  {canManageResources && <th>Actions</th>}
                </tr>
              </thead>
              <tbody>
                {resources.map((res) => {
                  const clampedPercent = Math.max(0, Math.min(100, res.stockPercent));
                  return (
                    <tr key={res.id} className={res.lowStock ? 'row-urgent' : undefined}>
                      <td>#{res.id}</td>
                      <td>
                        <strong>{res.name}</strong>
                        <div className="form-hint">{res.warehouseLocation}</div>
                      </td>
                      <td>{formatEnumLabel(res.category)}</td>
                      <td>
                        <strong>{res.availableStock.toLocaleString()}</strong> /{' '}
                        {res.initialStock.toLocaleString()} {res.unit}
                      </td>
                      <td style={{ minWidth: 185 }}>
                        <div className="progress-wrap">
                          <div className="progress-track">
                            <div
                              className={`progress-fill ${getStockBarClass(res)}`}
                              style={{ width: `${clampedPercent}%` }}
                            />
                          </div>
                          <div className="progress-meta">
                            <span>{res.stockPercent.toFixed(1)}% remaining</span>
                            {res.lowStock && (
                              <StatusBadge value="LOW_STOCK" label="Low stock" size="sm" />
                            )}
                          </div>
                        </div>
                      </td>
                      <td>
                        {res.lowStockAlertSent ? (
                          <StatusBadge value="LOW_STOCK_WARNING" label="Alert sent" size="sm" />
                        ) : (
                          <StatusBadge value="OK" tone="success" label="Normal" size="sm" />
                        )}
                      </td>
                      <td>{formatDateTime(res.updatedAt)}</td>
                      {canManageResources && (
                        <td>
                          <div className="table-actions">
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => setRestockResourceId(String(res.id))}
                            >
                              Restock
                            </button>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              disabled={res.availableStock <= 0}
                              onClick={() => setAllocResourceId(String(res.id))}
                            >
                              Allocate
                            </button>
                          </div>
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          )}
        </div>
      </section>

      {canViewAllocations && (
        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Shelter Allocation Ledger</h3>
              <p className="card-subtitle">
                Chronological history of supply dispatches to relief shelters.
              </p>
            </div>
            <div className="filter-bar">
              <div className="form-group">
                <label className="form-label" htmlFor="alloc-shelter-filter">
                  Shelter
                </label>
                <select
                  id="alloc-shelter-filter"
                  className="form-select"
                  value={allocationShelterFilter}
                  onChange={(e) => setAllocationShelterFilter(e.target.value)}
                >
                  <option value="">All shelters</option>
                  {shelters.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.name}
                    </option>
                  ))}
                </select>
              </div>
            </div>
          </div>

          <div className="table-container">
            {allocations.length === 0 ? (
              <div className="empty-state">No supply allocations recorded yet.</div>
            ) : (
              <table className="data-table">
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Item</th>
                    <th>Quantity</th>
                    <th>Shelter</th>
                    <th>Type</th>
                    <th>Notes</th>
                    <th>Dispatched by</th>
                    <th>Time</th>
                  </tr>
                </thead>
                <tbody>
                  {allocations.map((alloc) => (
                    <tr key={alloc.id}>
                      <td>#{alloc.id}</td>
                      <td>
                        <strong>{alloc.resourceName}</strong>
                        <div className="form-hint">{formatEnumLabel(alloc.category)}</div>
                      </td>
                      <td>
                        <strong>{alloc.quantity.toLocaleString()}</strong> {alloc.unit}
                      </td>
                      <td>{alloc.shelterName}</td>
                      <td>
                        {alloc.prePositioned ? (
                          <StatusBadge value="PRE_POSITIONED" tone="purple" label="Pre-positioned" size="sm" />
                        ) : (
                          <span className="form-hint">Standard</span>
                        )}
                      </td>
                      <td>{alloc.notes || '—'}</td>
                      <td>{alloc.allocatedByEmail || 'System'}</td>
                      <td>{formatDateTime(alloc.allocatedAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </section>
      )}
    </div>
  );
}

export default ResourcesPage;
