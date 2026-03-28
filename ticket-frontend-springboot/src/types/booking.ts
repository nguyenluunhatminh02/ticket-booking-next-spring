export interface Venue {
  id: string;
  name: string;
  address?: string;
  city: string;
  state?: string;
  country?: string;
  capacity?: number;
  latitude?: number;
  longitude?: number;
}

export type EventCategory = "CONCERT" | "SPORTS" | "THEATER" | "COMEDY" | "FESTIVAL" | "CONFERENCE" | "OTHER";
export type EventStatus = "DRAFT" | "PUBLISHED" | "ON_SALE" | "PRESALE" | "SOLD_OUT" | "CANCELLED" | "COMPLETED";
export type EventMode = "OFFLINE" | "ONLINE" | "HYBRID";
export type ReservationStatus = "PENDING" | "CONFIRMED" | "EXPIRED" | "CANCELLED";
export type PaymentStatus = "PENDING" | "PROCESSING" | "COMPLETED" | "FAILED" | "REFUNDED";
export type PaymentProvider = "STRIPE" | "PAYPAL" | "PAYOS";
export type SeatStatus = "AVAILABLE" | "RESERVED" | "SOLD" | "BLOCKED";
export type QueueStatus = "WAITING" | "ACTIVE" | "EXPIRED" | "COMPLETED";
export type TicketStatus = "VALID" | "USED" | "CANCELLED" | "EXPIRED";
export type DiscountType = "PERCENTAGE" | "FIXED_AMOUNT";

export interface EventResponse {
  id: string;
  name: string;
  description?: string;
  category: EventCategory;
  status: EventStatus;
  eventMode?: EventMode;
  streamingUrl?: string;
  muxPlaybackId?: string;
  bannerUrl?: string;
  eventDate: string;
  endDate?: string;
  totalTickets: number;
  availableTickets: number;
  maxTicketsPerUser: number;
  queueEnabled: boolean;
  venue: Venue;
  ticketTiers: TicketTier[];
}

export interface TicketTier {
  id: string;
  name: string;
  description?: string;
  price: number;
  effectivePrice?: number;
  currency: string;
  totalQuantity: number;
  availableQuantity: number;
}

export interface SeatResponse {
  id: string;
  section: string;
  rowName: string;
  seatNumber: number;
  status: SeatStatus;
  price: number;
  currency: string;
  tierName: string;
  label: string;
}

export interface ReservationResponse {
  id: string;
  eventId?: string;
  eventName: string;
  venueName?: string;
  status: ReservationStatus;
  totalAmount: number;
  discountAmount?: number;
  finalAmount?: number;
  couponCode?: string;
  currency: string;
  ticketCount: number;
  expiresAt?: string;
  createdAt?: string;
  items: ReservationItem[];
}

export interface ReservationItem {
  id: string;
  seatLabel: string;
  tierName: string;
  priceAtBooking: number;
  currency: string;
}

export interface PaymentResponse {
  id: string;
  reservationId: string;
  amount: number;
  currency: string;
  status: PaymentStatus;
  provider: string;
  clientSecret?: string;
  approvalUrl?: string;
  checkoutUrl?: string;
  completedAt?: string;
  createdAt?: string;
}

export interface ReserveTicketsRequest {
  eventId: string;
  tierId: string;
  seatIds?: string[];
  quantity: number;
}

export interface TicketResponse {
  id: string;
  ticketCode: string;
  eventId: string;
  eventName: string;
  eventCoverImageUrl?: string;
  eventDate?: string;
  venueName?: string;
  venueAddress?: string;
  eventMode?: EventMode;
  hasLivestream?: boolean;
  tierName: string;
  seatLabel?: string;
  price: number;
  currency: string;
  status: TicketStatus;
  qrCodeData: string;
  issuedAt: string;
  usedAt?: string;
  expiresAt?: string;
}

export interface Page<T> {
  content: T[];
  totalPages: number;
  totalElements: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
}

export interface CouponResponse {
  id: string;
  code: string;
  description?: string;
  discountType: DiscountType;
  discountValue: number;
  currency: string;
  maxUses?: number;
  currentUses: number;
  active: boolean;
  createdAt: string;
}

export interface ApplyCouponResponse {
  couponCode: string;
  discountAmount: number;
  originalAmount: number;
  finalAmount: number;
  currency: string;
  message: string;
}

export interface DashboardStats {
  totalEvents: number;
  onSaleEvents: number;
  soldOutEvents: number;
  totalReservations: number;
  confirmedReservations: number;
  totalPayments: number;
  totalRevenue: number;
  totalTicketsSold: number;
  totalCheckIns: number;
  averageOccupancyRate: number;
  topSellingEvents: { eventName: string; ticketsSold: number; revenue: number }[];
  revenueByDay: { date: string; revenue: number; ticketsSold: number }[];
}
