"use client";

import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import apiClient from "@/lib/api-client";
import type { TicketResponse, Page } from "@/types/booking";

export function useMyTickets(page = 0, size = 20) {
  return useQuery({
    queryKey: ["tickets", "my", page, size],
    queryFn: async () => {
      const { data } = await apiClient.get<Page<TicketResponse>>("/tickets/my", {
        params: { page, size },
      });
      return data;
    },
  });
}

export function useCancelTicket() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (ticketCode: string) => {
      const { data } = await apiClient.post<TicketResponse>(`/tickets/${ticketCode}/cancel`);
      return data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["tickets"] });
    },
  });
}

export function useTicketQrCode(ticketCode: string | null) {
  return useQuery({
    queryKey: ["ticket-qr", ticketCode],
    queryFn: async () => {
      const { data } = await apiClient.get(`/tickets/${ticketCode}/qr`, {
        responseType: "blob",
      });
      return URL.createObjectURL(data);
    },
    enabled: !!ticketCode,
    staleTime: 1000 * 60 * 30,
    // Revoke old ObjectURL when query data is replaced to prevent memory leaks
    structuralSharing: (oldData, newData) => {
      if (typeof oldData === 'string' && oldData.startsWith('blob:')) {
        URL.revokeObjectURL(oldData);
      }
      return newData;
    },
  });
}
