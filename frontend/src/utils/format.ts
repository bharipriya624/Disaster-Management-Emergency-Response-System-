const LABEL_OVERRIDES: Record<string, string> = {
  AUTHORITY: 'Authority',
  RESCUE_LEAD: 'Rescue Lead',
  RESOURCE_MANAGER: 'Resource Manager',
  COORDINATOR: 'Coordinator',
  CITIZEN: 'Citizen',
  CYCLONE_EARLY_WARNING: 'Cyclone Warning',
  CRITICAL_DISASTER_ALERT: 'Critical Alert',
  RESCUE_DISPATCH_ORDER: 'Rescue Dispatch',
  LOW_STOCK_WARNING: 'Low Stock',
  SHELTER_CAPACITY_ALERT: 'Shelter Capacity',
  GENERAL_ALERT: 'Notice',
  SHELTER_KITS: 'Shelter Kits',
  RESCUE_EQUIPMENT: 'Rescue Gear',
  PRE_OPENED: 'Pre-opened',
  IN_PROGRESS: 'In Progress',
  IN_TREATMENT: 'In Treatment',
  EN_ROUTE: 'En Route',
  OFF_DUTY: 'Off Duty',
  PRE_POSITIONED: 'Pre-positioned',
  WHATSAPP: 'WhatsApp',
  EMAIL: 'Email',
  CONSOLE: 'Console',
  IMMEDIATE: 'Immediate',
  LOW_STOCK: 'Low Stock',
  NEAR_CAPACITY: 'Near Capacity',
};

export function formatEnumLabel(value: string): string {
  const key = value.trim().toUpperCase().replace(/\s+/g, '_');
  if (LABEL_OVERRIDES[key]) {
    return LABEL_OVERRIDES[key];
  }
  return value
    .trim()
    .toLowerCase()
    .split('_')
    .filter(Boolean)
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ');
}

export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return iso;
  }
  return date.toLocaleString([], {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function formatTimeOnly(iso: string | null | undefined): string {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return iso;
  }
  return date.toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function isSafeWhatsappUrl(url: string | null | undefined): url is string {
  return typeof url === 'string' && url.startsWith('https://wa.me/');
}

export function getInitials(name: string | null | undefined): string {
  if (!name) {
    return 'OP';
  }
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) {
    return 'OP';
  }
  if (parts.length === 1) {
    return parts[0].slice(0, 2).toUpperCase();
  }
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}
