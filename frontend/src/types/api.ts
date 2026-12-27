// ============================================================================
// Enums (represented as string literal unions + const arrays for erasableSyntaxOnly)
// ============================================================================

export const ROLES = [
  'AUTHORITY',
  'RESCUE_LEAD',
  'RESOURCE_MANAGER',
  'COORDINATOR',
  'CITIZEN',
] as const;
export type Role = (typeof ROLES)[number];

export const DISASTER_TYPES = [
  'CYCLONE',
  'FLOOD',
  'EARTHQUAKE',
  'FIRE',
  'LANDSLIDE',
  'OTHER',
] as const;
export type DisasterType = (typeof DISASTER_TYPES)[number];

export const SEVERITY_LEVELS = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'] as const;
export type SeverityLevel = (typeof SEVERITY_LEVELS)[number];

export const DISASTER_STATUSES = [
  'ACTIVE',
  'CONTAINED',
  'RESOLVED',
  'CLOSED',
] as const;
export type DisasterStatus = (typeof DISASTER_STATUSES)[number];

export const URGENCY_LEVELS = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'] as const;
export type UrgencyLevel = (typeof URGENCY_LEVELS)[number];

export const DISTRESS_STATUSES = [
  'PENDING',
  'DISPATCHED',
  'IN_PROGRESS',
  'RESOLVED',
] as const;
export type DistressStatus = (typeof DISTRESS_STATUSES)[number];

export const RESCUE_TEAM_STATUSES = [
  'AVAILABLE',
  'DEPLOYED',
  'OFF_DUTY',
] as const;
export type RescueTeamStatus = (typeof RESCUE_TEAM_STATUSES)[number];

export const MISSION_STATUSES = [
  'ASSIGNED',
  'EN_ROUTE',
  'IN_PROGRESS',
  'COMPLETED',
] as const;
export type MissionStatus = (typeof MISSION_STATUSES)[number];

export const RESOURCE_CATEGORIES = [
  'FOOD',
  'WATER',
  'MEDICINE',
  'SHELTER_KITS',
  'RESCUE_EQUIPMENT',
] as const;
export type ResourceCategory = (typeof RESOURCE_CATEGORIES)[number];

export const SHELTER_STATUSES = [
  'PRE_OPENED',
  'OPEN',
  'FULL',
  'CLOSED',
] as const;
export type ShelterStatus = (typeof SHELTER_STATUSES)[number];

export const TREATMENT_STATUSES = [
  'WAITING',
  'IN_TREATMENT',
  'STABILIZED',
  'DISCHARGED',
] as const;
export type TreatmentStatus = (typeof TREATMENT_STATUSES)[number];

export const NOTIFICATION_TYPES = [
  'CYCLONE_EARLY_WARNING',
  'CRITICAL_DISASTER_ALERT',
  'RESCUE_DISPATCH_ORDER',
  'LOW_STOCK_WARNING',
  'SHELTER_CAPACITY_ALERT',
  'GENERAL_ALERT',
] as const;
export type NotificationType = (typeof NOTIFICATION_TYPES)[number];

export const NOTIFICATION_CHANNELS = [
  'EMAIL',
  'WHATSAPP',
  'CONSOLE',
] as const;
export type NotificationChannel = (typeof NOTIFICATION_CHANNELS)[number];

// ============================================================================
// Error Response
// ============================================================================

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  validationErrors: Record<string, string> | null;
}

// ============================================================================
// Auth DTOs (/api/auth)
// ============================================================================

export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
  role?: Role;
}

export interface CreateUserRequest {
  name: string;
  email: string;
  password: string;
  role: Role;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface UserSummary {
  id: number;
  name: string;
  email: string;
  role: Role;
  createdAt: string;
}

export interface AuthResponse {
  token: string;
  tokenType: string;
  expiresInMs: number;
  user: UserSummary;
}

// ============================================================================
// Cyclone Prediction DTOs (/api/ai/cyclone-prediction)
// ============================================================================

export interface CyclonePredictionRequest {
  region: string;
  seaSurfaceTempC?: number | null;
  atmosphericPressureHpa?: number | null;
  windSpeedKmph?: number | null;
  humidityPercent?: number | null;
  forecastHorizonDays: number;
  fetchLiveWeather?: boolean | null;
}

export interface CyclonePredictionResponse {
  predictionId: number;
  region: string;
  seaSurfaceTempC: number;
  atmosphericPressureHpa: number;
  windSpeedKmph: number;
  humidityPercent: number;
  forecastHorizonDays: number;
  cycloneProbabilityPercent: number;
  predictedSeverity: string;
  estimatedLandfallWindow: string;
  projectedImpactZones: string[];
  riskSummary: string;
  recommendedShelterBeds: number;
  recommendedFoodPackets: number;
  recommendedWaterLiters: number;
  recommendedMedicalKits: number;
  aiProviderUsed: string;
  earlyWarningTriggered: boolean;
  active: boolean;
  createdAt: string;
}

export interface CycloneInsightRequest {
  question: string;
}

export interface CycloneInsightResponse {
  question: string;
  answer: string;
  aiProviderUsed: string;
  activeForecastCount: number;
  activeIncidentCount: number;
  generatedAt: string;
}

// ============================================================================
// Disaster Incident DTOs (/api/disasters)
// ============================================================================

export interface CreateDisasterRequest {
  title: string;
  disasterType: DisasterType;
  location: string;
  severity: SeverityLevel;
  description: string;
}

export interface UpdateDisasterStatusRequest {
  status: DisasterStatus;
}

export interface DisasterResponse {
  id: number;
  title: string;
  disasterType: DisasterType;
  location: string;
  severity: SeverityLevel;
  description: string;
  status: DisasterStatus;
  reportedByName: string;
  reportedByEmail: string;
  createdAt: string;
  updatedAt: string;
}

// ============================================================================
// Distress Request DTOs (/api/distress-requests)
// ============================================================================

export interface CreateDistressRequest {
  disasterIncidentId?: number | null;
  callerName: string;
  contactPhone?: string | null;
  location: string;
  description: string;
  urgency: UrgencyLevel;
}

export interface UpdateDistressStatusRequest {
  status: DistressStatus;
}

export interface DistressResponse {
  id: number;
  disasterIncidentId: number | null;
  disasterTitle: string | null;
  callerName: string;
  contactPhone: string | null;
  location: string;
  description: string;
  urgency: UrgencyLevel;
  flaggedImmediate: boolean;
  status: DistressStatus;
  reporterEmail: string | null;
  createdAt: string;
}

// ============================================================================
// Rescue Team & Mission DTOs (/api/rescue)
// ============================================================================

export interface CreateRescueTeamRequest {
  name: string;
  specialization: string;
  baseZone: string;
  memberCount: number;
  leadUserId?: number | null;
}

export interface UpdateRescueTeamStatusRequest {
  status: RescueTeamStatus;
}

export interface RescueTeamResponse {
  id: number;
  name: string;
  specialization: string;
  baseZone: string;
  memberCount: number;
  leadUserId: number | null;
  leadEmail: string | null;
  status: RescueTeamStatus;
  createdAt: string;
}

export interface DispatchRescueRequest {
  requestId: number;
  teamId: number;
  priority: UrgencyLevel;
}

export interface UpdateMissionStatusRequest {
  status: MissionStatus;
  rescuedCount?: number | null;
  fieldNotes?: string | null;
}

export interface RescueMissionResponse {
  id: number;
  distressRequestId: number;
  distressLocation: string;
  callerName: string;
  rescueTeamId: number;
  rescueTeamName: string;
  priority: UrgencyLevel;
  status: MissionStatus;
  rescuedCount: number;
  fieldNotes: string | null;
  dispatchedByEmail: string | null;
  assignedAt: string;
  updatedAt: string;
  completedAt: string | null;
}

// ============================================================================
// Relief Resource & Allocation DTOs (/api/resources)
// ============================================================================

export interface CreateResourceRequest {
  name: string;
  category: ResourceCategory;
  unit: string;
  warehouseLocation: string;
  initialStock: number;
}

export interface RestockResourceRequest {
  quantity: number;
}

export interface AllocateResourceRequest {
  resourceId: number;
  shelterId: number;
  quantity: number;
  prePositioned?: boolean | null;
  notes?: string | null;
}

export interface ResourceResponse {
  id: number;
  name: string;
  category: ResourceCategory;
  unit: string;
  warehouseLocation: string;
  initialStock: number;
  availableStock: number;
  stockPercent: number;
  lowStock: boolean;
  lowStockAlertSent: boolean;
  updatedAt: string;
}

export interface ResourceAllocationResponse {
  id: number;
  resourceId: number;
  resourceName: string;
  category: ResourceCategory;
  unit: string;
  shelterId: number;
  shelterName: string;
  quantity: number;
  prePositioned: boolean;
  notes: string | null;
  allocatedByEmail: string | null;
  allocatedAt: string;
}

// ============================================================================
// Shelter & Evacuee DTOs (/api/shelters)
// ============================================================================

export interface CreateShelterRequest {
  name: string;
  location: string;
  maxCapacity: number;
  contactPerson: string;
  status?: ShelterStatus | null;
}

export interface UpdateShelterStatusRequest {
  status: ShelterStatus;
}

export interface ShelterResponse {
  id: number;
  name: string;
  location: string;
  maxCapacity: number;
  currentOccupancy: number;
  availableSpots: number;
  occupancyPercent: number;
  nearCapacityWarning: boolean;
  contactPerson: string;
  status: ShelterStatus;
  createdAt: string;
}

export interface RegisterEvacueeRequest {
  fullName: string;
  age: number;
  familyGroup?: string | null;
  medicalNeed?: string | null;
  urgency: UrgencyLevel;
}

export interface UpdateEvacueeTreatmentRequest {
  treatmentStatus: TreatmentStatus;
  assignedMedicalNote?: string | null;
}

export interface EvacueeResponse {
  id: number;
  shelterId: number;
  shelterName: string;
  fullName: string;
  age: number;
  familyGroup: string | null;
  medicalNeed: string | null;
  urgency: UrgencyLevel;
  treatmentStatus: TreatmentStatus;
  assignedMedicalNote: string | null;
  checkedOut: boolean;
  checkedInAt: string;
  updatedAt: string;
}

// ============================================================================
// Notification DTOs (/api/notifications)
// ============================================================================

export interface NotificationResponse {
  id: number;
  type: NotificationType;
  channel: NotificationChannel;
  targetRole: string;
  title: string;
  message: string;
  whatsappUrl: string | null;
  delivered: boolean;
  createdAt: string;
}

// ============================================================================
// Analytics & Audit Log DTOs (/api/analytics, /api/audit-logs)
// ============================================================================

export interface OperationalAnalyticsResponse {
  totalIncidents: number;
  activeIncidents: number;
  resolvedOrClosedIncidents: number;
  criticalActiveIncidents: number;
  pendingDistressRequests: number;
  immediateFlaggedDistressRequests: number;
  totalRescueTeams: number;
  availableRescueTeams: number;
  deployedRescueTeams: number;
  completedMissions: number;
  averageRescueResponseMinutes: number;
  totalShelters: number;
  totalShelterCapacity: number;
  totalShelterOccupancy: number;
  overallShelterOccupancyPercent: number;
  nearFullSheltersCount: number;
  totalEvacuees: number;
  urgentMedicalEvacuees: number;
  totalResources: number;
  lowStockResourcesCount: number;
  activeCycloneForecasts: number;
  totalForecastsGenerated: number;
  highRiskForecastsCount: number;
}

export interface AuditLogResponse {
  id: number;
  actorEmail: string;
  actorRole: string;
  action: string;
  entityType: string;
  entityId: number | null;
  details: string;
  createdAt: string;
}
