"use client";

import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import apiClient, { getErrorMessage } from "@/lib/api-client";
import type { EventResponse, ReservationResponse, PaymentResponse, ReserveTicketsRequest, Page } from "@/types/booking";
import type { ApiResponse } from "@/types/auth";
import { toast } from "sonner";

export function useEvents(page = 0, size = 12) {
  return useQuery({
    queryKey: ["events", page, size],
    queryFn: async () => {
      const { data } = await apiClient.get<Page<EventResponse>>("/events", {
        params: { page, size, status: "ON_SALE,PRESALE" },
      });
      return data;
    },
  });
}

export function useEvent(eventId: string) {
  return useQuery({
    queryKey: ["event", eventId],
    queryFn: async () => {
      const { data } = await apiClient.get<EventResponse>(`/events/${eventId}`);
      return data;
    },
    enabled: !!eventId,
  });
}

export function useReservations() {
  return useQuery({
    queryKey: ["reservations"],
    queryFn: async () => {
      const { data } = await apiClient.get<ReservationResponse[]>("/bookings");
      return data;
    },
  });
}

export function useReserveTickets() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (request: ReserveTicketsRequest) => {
      const { data } = await apiClient.post<ReservationResponse>("/bookings/reserve", request);
      return data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["reservations"] });
      queryClient.invalidateQueries({ queryKey: ["events"] });
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  });
}

export function useCancelReservation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (reservationId: string) => {
      const { data } = await apiClient.post<ReservationResponse>(`/bookings/${reservationId}/cancel`);
      return data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["reservations"] });
      queryClient.invalidateQueries({ queryKey: ["events"] });
      toast.success("Reservation cancelled");
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  });
}

export function useInitiatePayment() {
  return useMutation({
    mutationFn: async ({ reservationId, provider }: { reservationId: string; provider: string }) => {
      const { data } = await apiClient.post<PaymentResponse>("/payments/initiate", { reservationId, provider });
      return data;
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  });
}

export function usePaymentStatus(reservationId: string | undefined) {
  return useQuery({
    queryKey: ["paymentStatus", reservationId],
    queryFn: async () => {
      try {
        const { data } = await apiClient.get<PaymentResponse>(`/payments/status/${reservationId}`);
        return data;
      } catch (err: unknown) {
        if (
          err &&
          typeof err === "object" &&
          "response" in err &&
          (err as { response?: { status?: number } }).response?.status === 404
        ) {
          return null;
        }
        throw err;
      }
    },
    enabled: !!reservationId,
    refetchInterval: (query) => {
      const data = query.state.data;
      // Stop polling once payment is completed or failed
      if (data && (data.status === "COMPLETED" || data.status === "FAILED")) return false;
      return 10000;
    },
    retry: false,
  });
}
