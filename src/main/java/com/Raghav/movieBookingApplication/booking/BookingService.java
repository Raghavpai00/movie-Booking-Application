package com.Raghav.movieBookingApplication.booking;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.Raghav.movieBookingApplication.common.BookingStatus;
import com.Raghav.movieBookingApplication.globalException.BadRequestException;
import com.Raghav.movieBookingApplication.globalException.ConflictException;
import com.Raghav.movieBookingApplication.globalException.ResourceNotFoundException;
import com.Raghav.movieBookingApplication.show.Show;
import com.Raghav.movieBookingApplication.show.ShowRepository;
import com.Raghav.movieBookingApplication.user.User;
import com.Raghav.movieBookingApplication.user.UserRepository;

@Service
public class BookingService {

	@Autowired
	private BookingRepository bookingRepository;
	
	@Autowired
	private ShowRepository showRepository;
	
	@Autowired
	private UserRepository userRepository;
	
	
	@Transactional
	public Booking createBooking(BookingDTO bookingDTO) {
		Show show=showRepository.findByIdForUpdate(bookingDTO.getShowId())
				.orElseThrow(() -> new ResourceNotFoundException("Show not found"));
		
		if(!isSeatAvailable(show.getId(),bookingDTO.getNumberOfSeats())) {
			throw new ConflictException("Not enough seats are available");
		}
		
		if(bookingDTO.getSeatNumbers().size() != bookingDTO.getNumberOfSeats()) {
			throw new BadRequestException("seat numbers and number of seats must be equal");
		}
		validateDuplicateSeats(show.getId(),bookingDTO.getSeatNumbers());
		
		User user=userRepository.findById(bookingDTO.getUserId())
								.orElseThrow(() -> new ResourceNotFoundException("User Not Found"));
		
		Booking booking=new Booking();
		booking.setUser(user);
		booking.setShow(show);
		booking.setNumberOfSeats(bookingDTO.getNumberOfSeats());
		booking.setSeatNumbers(bookingDTO.getSeatNumbers());
		booking.setPrice(calculateTotalAmount(show.getPrice(),bookingDTO.getNumberOfSeats()));
		booking.setBookingTime(LocalDateTime.now());
		booking.setBookingStatus(BookingStatus.PENDING);
		
		return bookingRepository.save(booking);
	}
	
	
	public List<Booking> getUserBookings(Long userId){
		return bookingRepository.findByUserId(userId);
	}
	
	public List<Booking> getShowBookings(Long showId){
		return bookingRepository.findByShowId(showId);
	}
	
	public Booking confirmedBookings(Long bookingId) {
		Booking booking=bookingRepository.findById(bookingId)
							.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		
		if(booking.getBookingStatus() != BookingStatus.PENDING) {
			throw new ConflictException("Booking is not in pending state");
		}
		
		//PAYMENT PROCESS
		booking.setBookingStatus(BookingStatus.CONFIRMED);
		return bookingRepository.save(booking);
	}
	
	
	public Booking cancelBookings(Long bookingId) {
		Booking booking=bookingRepository.findById(bookingId)
				.orElseThrow(()->new ResourceNotFoundException("Booking not found"));
		
		validateCancellation(booking);
		
		booking.setBookingStatus(BookingStatus.CANCELLED);
		return bookingRepository.save(booking);
	}
	
	public void validateCancellation(Booking booking) {
		LocalDateTime showTime=booking.getShow().getShowTime();
		LocalDateTime deadLineTime=showTime.minusHours(2);
		
		if(LocalDateTime.now().isAfter(deadLineTime)) {
			throw new ConflictException("cannot cancel the booking");
		}
		if(booking.getBookingStatus()==BookingStatus.CANCELLED) {
			throw new ConflictException("Booking already been cancelled");
		}
	}
	
	public List<Booking> getBookingsByStatus(BookingStatus bookingStatus) {
	    List<Booking> bookings = bookingRepository.findByBookingStatus(bookingStatus);

	    if (bookings.isEmpty()) {
	        throw new RuntimeException("No bookings found with status: " + bookingStatus);
	    }

	    return bookings;
	}
	
	
	
	public boolean isSeatAvailable(Long showId,Integer numberOfSeats) {
		Show show=showRepository.findById(showId)
				.orElseThrow(() -> new ResourceNotFoundException("Show not found"));
		
		int bookedSeats=show.getBookings().stream()
				.filter(booking -> booking.getBookingStatus() != BookingStatus.CANCELLED)
				.mapToInt(Booking::getNumberOfSeats)
				.sum();
		
		return(show.getTheater().getTheaterCapacity() - bookedSeats) >= numberOfSeats;
		}
	
	public void validateDuplicateSeats(Long showId,List<String> seatNumbers) {
		Show show=showRepository.findById(showId)
				.orElseThrow(() -> new ResourceNotFoundException("Show not found"));
		
		Set<String> occupiedSeats=show.getBookings().stream()
									  .filter(b->b.getBookingStatus() != BookingStatus.CANCELLED)
									  .flatMap(b->b.getSeatNumbers().stream())
									  .collect(Collectors.toSet());
		
		List<String> duplicateSeats=seatNumbers.stream()
												.filter(occupiedSeats::contains)
												.collect(Collectors.toList());
		
		if(!duplicateSeats.isEmpty()){
			throw new ConflictException("Seats are already booked");
		}
	}
	
	public Double calculateTotalAmount(Double price , Integer numberOfSeats) {
		return price * numberOfSeats;
	}
}
