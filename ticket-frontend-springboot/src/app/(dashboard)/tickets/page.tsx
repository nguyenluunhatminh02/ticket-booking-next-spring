"use client";

import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Button } from "@/components/ui/button";
import { useMyTickets, useCancelTicket } from "@/hooks/use-tickets";
import { formatDate } from "@/lib/utils";
import { Ticket, Calendar, MapPin, Loader2 } from "lucide-react";

export default function TicketsPage() {
  const { data: tickets, isLoading } = useMyTickets();
  const cancelTicket = useCancelTicket();

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">My Tickets</h1>

      {isLoading ? (
        <div className="space-y-4">{[...Array(3)].map((_, i) => <Skeleton key={i} className="h-32 w-full" />)}</div>
      ) : !tickets || tickets.content.length === 0 ? (
        <Card>
          <CardContent className="text-center py-16">
            <Ticket className="h-16 w-16 text-muted-foreground mx-auto mb-4" />
            <p className="text-lg font-semibold">No tickets yet</p>
            <p className="text-sm text-muted-foreground mt-1">Browse events to book your first ticket!</p>
          </CardContent>
        </Card>
      ) : (
        <div className="space-y-4">
          {tickets.content.map((ticket) => (
            <Card key={ticket.id} className="overflow-hidden">
              <div className="flex">
                <div className={`w-2 ${ticket.status === "VALID" ? "bg-green-500" : ticket.status === "CANCELLED" ? "bg-red-500" : "bg-yellow-500"}`} />
                <div className="flex-1">
                  <CardHeader className="pb-2">
                    <div className="flex items-center justify-between">
                      <CardTitle className="text-lg">{ticket.eventName}</CardTitle>
                      <Badge
                        variant={ticket.status === "VALID" ? "default" : ticket.status === "CANCELLED" ? "destructive" : "secondary"}
                        className="text-xs"
                      >
                        {ticket.status}
                      </Badge>
                    </div>
                    <CardDescription>{ticket.tierName} &bull; Seat: {ticket.seatLabel || "General"}</CardDescription>
                  </CardHeader>
                  <CardContent className="space-y-2">
                    <div className="flex items-center gap-4 text-sm text-muted-foreground">
                      <div className="flex items-center gap-1.5">
                        <Calendar className="h-3.5 w-3.5" />
                        <span>{ticket.eventDate ? formatDate(ticket.eventDate) : "TBD"}</span>
                      </div>
                      <div className="flex items-center gap-1.5">
                        <MapPin className="h-3.5 w-3.5" />
                        <span>{ticket.venueName}</span>
                      </div>
                    </div>
                    <div className="flex items-center justify-between pt-2">
                      <span className="font-bold text-lg">${ticket.price?.toFixed(2)}</span>
                      {ticket.status === "VALID" && (
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => cancelTicket.mutate(ticket.ticketCode)}
                          disabled={cancelTicket.isPending}
                          className="text-destructive hover:text-destructive"
                        >
                          {cancelTicket.isPending && <Loader2 className="mr-1.5 h-3 w-3 animate-spin" />}
                          Cancel
                        </Button>
                      )}
                    </div>
                  </CardContent>
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}
    </div>
  );
}
